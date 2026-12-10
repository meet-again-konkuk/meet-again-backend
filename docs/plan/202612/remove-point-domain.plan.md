# Plan: point domain(앱 내 재화 「인연」) 제거

- 작성일: 2026-12-10
- 작업 유형: 리팩토링 (삭제)
- 브랜치: `refactor/remove-point-domain` (기준 origin/develop `5c6ac02`) · 보존 branch `archive/point-domain`
- 단일 모드 사유: 프로덕션·테스트에 더한 줄은 import와 빈 줄을 제외해 32줄이다. point 호출 경로를 제거하는 변경 하나에 집중하므로 PR 하나로 리뷰한다.
- 결정 근거: 2026-07-10 제거 결정(`docs/api-todo.md` 「인연 (앱 내 재화)」) · 2026-12-10 grilling 인터뷰 r1(`diagrams/2026-12-10-point-domain-제거-인터뷰-r1.html`)

## 요구사항 요약

point domain 전체를 지운다. 대상은 package `com.konkuk.ma.domain.point`·`com.konkuk.ma.payment`, module `ma-payment-core`, 그리고 discount 다. 2026-07-10 에 이미 정한 일이다. 근거는 넷이다.
- 인연을 차감하는 기능이 0곳이다.
- 프론트가 `/api/points` 를 부르지 않는다.
- 결제 승인 구현은 `MockPaymentApprover` 하나뿐이다.
- withdrawal batch·Redis·module 을 유지하는 비용이 든다.

### 확정된 결정

| # | 결정 | 출처 |
|---|---|---|
| D1 | 지우기 전 develop 시점을 `archive/point-domain` branch 로 남긴다. 복원 레퍼런스다 | api-todo 진행 순서 1 |
| D2 | 제거는 PR 하나(`refactor/remove-point-domain`)로 한다 | api-todo 진행 순서 3 · 크기 하한 |
| D3 | DROP TABLE 은 새 migration script 로만 준비한다. PR 에서 실행하지 않는다 | api-todo 진행 순서 4 |
| D4 | DROP 은 **이번 배포**에서 실행한다. 순서는 새 코드 배포 → 탈퇴 batch·주요 API smoke → DROP script 다. 같은 배포 창에서 대기 중인 `20260820_member_photo_storage_key.sql` 과 함께 처리한다 | 인터뷰 r1 Q1 |
| D5 | withdrawal backup 에서 `pointBalance`·`pointHistories` 두 필드를 빼고 새 backup 부터 적용한다. 이미 저장된 backup 파일은 그대로 둔다 | 실측 — backup 을 다시 읽는 프로덕션 코드 0 (`MemberBackupStorage` 는 `store` 하나) |
| D6 | Redis key `point-products:all` 은 손대지 않는다. TTL 7일(`PointProductCacheDao.kt:14`)로 저절로 사라진다 | 실측 |
| D7 | discount(`DiscountPolicy`·`CachedDiscount`·`CachedDiscountJacksonConfig`·discount table 3개)도 함께 지운다 | 실측 — point 밖 사용처 0 |
| D8 | `ddl.sql` 에서 point table 6개의 CREATE 블록을 지운다. 이미 실행된 `20260706_add_indexes.sql` 은 history 라 그대로 둔다 | precedent X룸 theme 제거 `8f4f88f` (ddl.sql 을 그 자리에서 고침) |
| D9 | 완료 계획서(`docs/plan/complete/point-charge.plan.md`·`point-product-query.plan.md`·`discount-policy.plan.md`)와 과거 계획서의 point 언급은 history 라 그대로 둔다 | precedent X룸 theme 제거 때 완료 계획서 유지 |
| D10 | `ErrorCode.PAYMENT_APPROVAL_FAILED` 와 point 전용 validation message 5개를 지운다. `IDEMPOTENCY_KEY_REQUIRED` 도 포함된다(`ChargePointRequest` 에서만 쓴다) | 실측 — 프론트 참조 0 |

## 기능 목록

세로 기능 = 부르는 쪽 → domain → infra 끝단. 크기는 프로덕션 + 테스트의 **더한 줄**이고 import 줄은 뺀다(문서 제외) — [[task-split]] 「크기 하한」. 지운 줄은 참고로만 적는다.

| 기능 | 부르는 쪽 → domain → infra | 예상 파일 | 프로덕션 더한 줄 | 테스트 더한 줄 | 합 | 지운 줄(참고) | 근거 | Step |
|---|---|---|---|---|---|---|---|---|
| **1 point domain 제거** | — | 하위 합 | 약 30 | 약 10 | 약 40 | 약 4,200 | — | 1 |
| 1.1 point API 제거 | `PointChargeApi`·`PointQueryApi` → `PointChargeService`·`PointQueryService` → DAO·Redis cache·`MockPaymentApprover` | 삭제 87 · 수정 8 | 0 | 0 | 0 | 약 4,050 | investigation 실측 — point 디렉토리 84파일 3,859줄 + 밖 3파일 150줄. 수정분은 `SecurityConfig`·`ErrorCode`·`GlobalExceptionHandler`·`ValidationPatterns`·`RowEntityMapper`·`ObfuscationType`·`EntityType`·`main.adoc` | 1 |
| 1.2 탈퇴 batch 에서 point 걷어내기 | `memberWithdrawalCompleteJob` → `MemberWithdrawalBackupCollector`·`MemberDataCleaner` → `MemberWithdrawalBackup` | 수정 5 | 0 | 약 10 | 약 10 | 약 45 | `MemberDataCleaner.kt:13,23,35,52-54` · `MemberWithdrawalBackupCollector.kt:11-12,28-29,49-50` · `MemberWithdrawalBackup.kt:10-11,22-23` · 테스트 2개의 point 구간. 더한 줄은 TC-1 단언 | 1 |
| 1.3 schema·build 정리 | `ddl.sql` · 새 migration · `settings.gradle.kts` · `ma-boot-web/build.gradle.kts` | 수정 3 · 새 1 | 약 30 | 0 | 약 30 | 약 105 | ddl.sql 블록 265-284·287-304·307-311·314-318·422-441·444-470 · DROP 6문 + 머리 안내(precedent `20260820_member_photo_storage_key.sql` 머리 형식) | 1 |

문서 변경은 합에 넣지 않는다.
- `docs/api-todo.md`: 완료된 API 표 96-97행을 지우고, 「인연 (앱 내 재화)」 section 을 「작업할 내용 없음」으로 바꾼다.
- `README.md`: 3·22·41-57행.
- `docs/member-withdrawal-cleanup.md`: 29-30행.

## 영향 범위 분석

### 영향 모듈·범위

| 모듈 / 영역 | 무엇이 달라지나(동작·데이터·계약) | 신규/수정/삭제 |
|---|---|---|
| `ma-boot-web` · point API | `GET /api/points`(인연 상품 목록)·`POST /api/points`(인연 충전)가 사라진다. REST Docs `point/charge.adoc`·`find-products.adoc` 와 `main.adoc` 의 `[[point]]` section(256-270행)도 사라진다 | 삭제 |
| `ma-boot-web` · 공통 | `SecurityConfig.kt:44` 의 `POST /api/points` matcher, `ErrorCode.PAYMENT_APPROVAL_FAILED`(402), `GlobalExceptionHandler` 의 `PaymentApprovalFailedException` 처리, point validation message 5개를 지운다 | 수정 |
| `ma-domain-core` · point | point·discount·history·payment·port 전부 | 삭제 |
| `ma-domain-core` · withdrawal | backup 에서 `pointBalance`·`pointHistories` 가 빠진다. 탈퇴 정리 순서에서 `cleanPoint`(`MEMBER_POINTS` soft delete)가 빠진다. job 의 step 구성은 그대로다(`memberWithdrawalCleanupStep` 하나) | 수정 |
| `ma-domain-core` · 공통 | `ObfuscationType.POINT_HISTORY`, `EntityType.POINT_PRODUCT`·`POINT_HISTORY`·`MEMBER_POINT`, `DomainDependencyTest` 의 `"..point.."` | 수정 |
| `ma-db-core` | point table 6개의 Exposed table·entity·DAO·repository 를 지운다. `RowEntityMapper.toPointProductEntity` 를 지운다. `ddl.sql` 의 CREATE 블록 6개를 지우고 DROP migration 을 더한다 | 삭제 · 수정 · 신규 |
| `ma-redis-core` | `point-products:all` cache DAO·entity 와 `CachedDiscountJacksonConfig` 를 지운다 | 삭제 |
| `ma-payment-core` | module 을 통째로 지운다(`settings.gradle.kts:13`, `ma-boot-web/build.gradle.kts:28`) | 삭제 |
| 운영 DB | 배포 뒤 DROP script 를 실행하면 point table 6개가 사라진다(D4) | 운영 작업 |

### 의존성 관계

- FK 가 없다. `ddl.sql` 에 `REFERENCES` 가 0개다. 다른 table 이 point table 에 기대지 않는다.
- point 를 부르는 쪽은 point API 와 탈퇴 batch 둘뿐이다. Spring Batch job 6개 중 point 를 직접 읽는 job 은 없고, `@Scheduled` 도 0개다.
- 프론트 origin/develop `38157e4` 에는 `/api/points`·`PAYMENT_APPROVAL_FAILED` 참조가 0개다. 화면 문구의 「인연」은 매칭 상대라는 뜻이다(`card_screen.dart:404` 등).

### 구현 구조 — 안

새로 만드는 클래스는 없다. 지우고 고치는 자리만 있다. precedent 는 X룸 theme 제거(`8f4f88f`)다. 그때는 모델을 지우고 ddl.sql 을 그 자리에서 고쳤다. **이름과 모양은 스켈레톤 단계가 [[code-impl]] · [[clean-architecture]] · [[db-access]] 원문과 대조해 정한다 — 이 표와 스킬이 어긋나면 스킬이 이긴다**(이 표는 「확정된 결정」이 아니다).

그림: diagrams/2026-12-10-point-domain-제거-계획서.html

| 모듈 · 패키지 | 새로 / 고침 / 삭제 | 클래스 | Step |
|---|---|---|---|
| `ma-db-core` · `script/migration` | 새 | `20261210_drop_point_tables.sql`(안) — 머리 안내 형식은 precedent `20260820_member_photo_storage_key.sql` | 1 |
| `ma-domain-core` · `withdrawal.domain` | 고침 | `MemberWithdrawalBackup` · `MemberWithdrawalBackupCollector` · `MemberDataCleaner` | 1 |
| `ma-boot-web` · `support` | 고침 | `SecurityConfig` · `ErrorCode` · `GlobalExceptionHandler` · `ValidationPatterns` | 1 |
| `ma-domain-core` · 공통 | 고침 | `ObfuscationType` · `EntityType` | 1 |
| `ma-db-core` · `domain.common` | 고침 | `RowEntityMapper` | 1 |
| 각 module · `point`·`payment` | 삭제 | 84파일 + `PointVocabulary` · `CachedDiscountJacksonConfig`(+Test) | 1 |

## 구현 전 점검

| 점검 | 해당 | 이유 |
|---|---|---|
| data-consistency | 해당 없음 | 쓰기를 새로 만들거나 순서·트랜잭션 경계를 바꾸지 않는다. 탈퇴 batch 의 「backup 저장(파일) → DB 정리」 순서는 그대로이고, 정리 대상에서 point 하나가 빠질 뿐이다. 따로 저장하는 계산값(카운터·상태)도 생기지 않는다 |
| performance-baseline | 해당 없음 | 읽는 양·반복·동시성·외부 호출·적재 설정을 늘리지 않는다. 탈퇴 batch 에서 회원당 조회가 2번(`findOneOrInitial`·`find`), delete 가 1번 줄 뿐이다 |

## 구현 계획

### Step 1: point domain 제거

- 목표: point·payment·discount 코드와 schema 를 지운다. 그것을 부르던 자리(탈퇴 batch·공통 설정·문서)를 정리하고 DROP script 를 준비한다.
- 작업 내용:
  - 착수 전에 origin/develop 시점으로 `archive/point-domain` branch 를 만들어 push 한다(D1).
  - TC-1 단언을 먼저 넣고 RED 를 확인한다. 지금 backup JSON 에는 `pointBalance` 가 있어서 실패한다.
  - withdrawal 3개 클래스에서 point 필드·주입·`cleanPoint` 를 걷어낸다(D5).
  - point·payment·discount 파일 87개를 지우고, `ma-payment-core` module 을 settings·build 에서 뺀다(D7).
  - 리뷰에서 point가 마지막 호출자였던 `Money`·`JsonRedisTemplate`을 확인했다. 두 클래스와 `MoneyTest`, Redis module의 전용 JSON 의존성까지 제거했다.
  - 공통 클래스의 point 항목을 지운다(D10). 대상은 `ObfuscationType`·`EntityType`·`RowEntityMapper`·`DomainDependencyTest` 다.
  - `ddl.sql` 에서 CREATE 블록 6개를 지우고(D8), 새 migration 에 DROP 6문을 둔다. script 머리에는 「새 코드 배포·smoke 뒤에만 실행 — 옛 코드는 탈퇴 batch 에서 `MEMBER_POINTS` 를 지운다」와 실행 직전 6개 table `COUNT(*)` 확인을 적는다(D3·D4). 문은 `DROP TABLE IF EXISTS` 로 써서 다시 실행해도 실패하지 않게 한다.
  - 문서를 고친다. `api-todo.md` 에서 완료된 API 표 2행을 지우고 「인연」 section 을 「작업할 내용 없음」으로 바꾼다. `README.md`, `member-withdrawal-cleanup.md`, `main.adoc` 도 고친다.
  - PR 본문의 배포 체크리스트에 D4 순서를 적는다. `to-do.md` 에는 「이번 배포 때 DROP script 실행」을 남긴다.
- 영향 모듈: `ma-boot-web` · `ma-boot-batch`(테스트) · `ma-domain-core` · `ma-db-core` · `ma-redis-core` · `ma-payment-core` · `ma-file-storage`(테스트)
- 파이프라인: `/tdd-pipeline` 단일 모드. RED 는 TC-1 이다.

## 리스크 및 주의사항

- DROP 을 새 코드보다 먼저 실행하면 옛 코드의 탈퇴 batch 가 `MEMBER_POINTS` delete 에서 실패한다(`MemberDataCleaner.kt:35,52-54`). 대응: script 머리와 PR 배포 체크리스트에 순서를 적는다(D4).
- DROP 뒤 옛 코드로 rollback 해도 같은 실패가 난다. 대응: `archive/point-domain` 의 `ddl.sql` CREATE 블록 6개로 빈 table 을 다시 만든다. 지워지는 데이터는 mock 결제분뿐이다.
- 운영 DB 의 point row 수와 운영 배포 여부는 레포에서 재지 못했다(prod yml·CI·Dockerfile 0). 대응: script 머리 안내에 실행 직전 `COUNT(*)` 확인을 둔다.
- 같은 이름의 인덱스 `idx_point_history_owner_id` 가 `ddl.sql:469` 와 `20260706_add_indexes.sql:41-42` 두 곳에 있다. `20260706` 은 이미 실행된 history 라 그대로 둔다. 인덱스는 DROP TABLE 때 함께 사라진다.

## 테스트 전략

| ID | 구분 | 상황 | 기대 결과 | 검증 층 | Step |
|---|---|---|---|---|---|
| TC-1 | 정상 | 탈퇴 유예가 끝난 회원 하나에 게시글·기억 등이 있다. `memberWithdrawalCompleteJob` 을 돌린다 | backup 파일 `withdrawal-backup/{memberId}.json` 에 `pointBalance`·`pointHistories` key 가 없다. 기존 section(기억 제목·storageKey 등)은 그대로 있다 | 진입점 통합 (batch job → DB → Local backup) | 1 |
| TC-2 | 정상 | 같은 job 에서 point 를 뺀 나머지 정리를 확인한다 | 인증·매칭·커뮤니티·알림·X룸·사진 정리와 회원 익명화가 지금과 같다. 기존 `MemberWithdrawalCompleteJobIntegrationTest` 에서 point 구간(224·239-240·256·275행)만 빠진다 | 진입점 통합 | 1 |
| TC-3 | 정상 | point 필드가 없는 `MemberWithdrawalBackup` 을 직렬화한다 | JSON 이 만들어지고 나머지 필드는 지금과 같다. `JacksonMemberBackupSerializerTest` 에서 point fixture 만 빠진다 | 단위 | 1 |
| TC-4 | 정상 | domain 의존 규칙 검사에서 `"..point.."` 항목을 뺀다 | `DomainDependencyTest` 가 통과한다 | 단위 (ArchUnit) | 1 |

## 빌드 및 실기동 검증

| ID | 구분 | 상황 | 기대 결과 | 검증 층 | Step |
|---|---|---|---|---|---|
| TC-5 | 정상 | 전체 테스트를 돌린다(`./gradlew test -x bootJar --continue`) | 모든 module 이 GREEN 이다. point·payment 를 import 하는 코드가 남지 않는다(`git grep -E 'import com.konkuk.ma.(domain.)?(point\|payment)'` 0) | 빌드 | 1 |
| TC-6 | 정상 | 로컬에서 web·batch 를 bootRun 하고 `GET /api/points`·`POST /api/points` 를 부른다 | 두 앱 모두 뜬다. 두 요청 모두 없는 path 일 때의 응답을 받는다 | 실기동 | 1 |
| TC-7 | 정상 | 로컬 MariaDB 에 `archive/point-domain` 의 `ddl.sql` 로 schema 를 만들고, 새 DROP migration 을 두 번 실행한다 | 6개 table 만 사라지고 다른 table 은 그대로다. 두 번째 실행도 오류가 없다 | 실기동 (DB) | 1 |

## 구현 시 참조 (규칙 본문은 복제하지 않음)

- 객체/서비스 구현 규칙: [[code-impl]]
- 모듈·패키지 배치: [[clean-architecture]]
- DB 접근·DDL: [[db-access]]
- 가독성/네이밍/함수: [[clean-code]]
- 테스트 작성: [[kotest-writing]]
- API 문서화(삭제 반영): [[rest-docs-writing]]
