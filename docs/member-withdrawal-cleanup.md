# 회원 탈퇴 익명화 배치 — 삭제 vs 익명화 기준

유예 만료 회원 익명화 배치(`memberWithdrawalCompleteJob`)가 도메인별로 **무엇을 삭제하고 무엇을 익명화(보존)하는지**와 그 판단 기준을 정리한다.

## 실행 순서

`memberWithdrawalCompleteJob`의 `memberWithdrawalCleanupStep`이 회원을 chunk 단위로 처리합니다. `inputDate`를 지정하면 그 날짜를 기준으로 유예 만료를 확인하고, 생략하면 오늘을 기준으로 합니다. 재실행 시 이미 soft delete한 회원은 Reader의 조회 대상에서 빠집니다.

```mermaid
sequenceDiagram
    participant J as memberWithdrawalCleanupStep
    participant R as ExpiredWithdrawalMemberItemReader
    participant P as MemberBackupItemProcessor
    participant A as MemberBackupArchiver
    participant W as MemberPurgeItemWriter
    participant C as MemberDataCleaner
    J->>R: 유예가 끝난 회원 조회
    J->>P: 회원 backup 요청
    P->>A: withdrawal-backup/{memberId}.json 저장
    J->>W: backup을 마친 회원 chunk 전달
    W->>C: 연관 데이터 정리 및 회원 익명화
```

새 backup JSON에는 `pointBalance`·`pointHistories`가 빠집니다. 기존 backup 파일은 이전 형식으로 보존합니다.

---

## 한 줄 기준

- **삭제(delete)** — *탈퇴자 본인만의 것.* 보존해도 의미 없거나 보존하면 안 되는 데이터 (본인 소유 자원 · 본인 행위 흔적).
- **보존 및 익명화** — 다른 회원이 보는 데이터나 보존할 이력은 row를 유지합니다. Member의 이메일은 `withdrawn_{id}@deleted.local`로 바꿉니다.

> 핵심 질문: **"이 데이터가 탈퇴자만의 것인가, 아니면 다른 사용자에게 보이거나 남겨야 할 기록인가?"**
> 전자면 삭제, 후자면 익명화 보존.

---

## 도메인별 처리

`MemberDataCleaner`가 회원과 연관 데이터를 처리하는 기준입니다.

| Domain | 대상 데이터 | 처리 | 방식 | 이유 |
|---|---|---|---|---|
| auth | refresh token | **삭제** | hard | 본인 전용 휘발성 인증 토큰, 보존 의미 없음 |
| matching | 내가 등록한 타겟정보(`TargetInfo`, register=본인) | **삭제** | soft | 본인이 등록한 "찾는 상대" 정보 |
| matching | 내 매칭 결과(`MatchingResult`, **register**=본인) | **삭제** | soft | 내 매칭 목록 = 본인 것 |
| matching | 상대가 보는 매칭 결과(`MatchingResult`, **target**=본인) | **보존** | — | 상대방 매칭 목록에 남기고 조회에서 탈퇴 상태 표시 |
| community | 게시글(`Post`) | **보존** | — | `authorId`로 익명화한 회원을 참조 |
| community | 댓글(`Comment`) | **보존** | — | `authorId`로 익명화한 회원을 참조 |
| community | 내가 누른 게시글/댓글 좋아요(`PostLike`/`CommentLike`) | **삭제** | hard | 본인 행위 흔적 |
| support | 문의(`Inquiry`) | **보존** | — | `authorId`로 익명화한 회원을 참조 |
| notification | 수신 알림과 댓글 알림 설정 | **삭제** | hard | 본인 전용 알림과 설정 |
| xroom | 소유한 Xroom·Memory·Media | **삭제** | soft | 본인 전용 방 (단방향, 상대 영향 없음) |
| memberPhoto | 프로필 사진 (스토리지 파일 + 레코드) | **삭제** | 파일 삭제 + soft | 개인정보, 물리·논리 모두 제거 |
| member | 회원 본체(`Member`) | **익명화 + soft delete** | update | PII 익명화 후 논리 삭제 (아래 참조) |

### 회원 본체 익명화(`Member.anonymize` + `anonymizeAndSoftDelete`)

| 필드 | 익명화 후 값 |
|------|-------------|
| email | `withdrawn_{id}@deleted.local` |
| password / nickname / name / phoneNumber / birthDate / region | `WithdrawnSentinel.*` (고정 sentinel) |
| highSchool / university / profileImageUrl | `null` |
| deleted | `true` (soft delete) |

---

## 익명화 식별자 규칙

- 익명 이메일: `Email.withdrawn(memberId)` → **`withdrawn_{id}@deleted.local`** (`Email.WITHDRAWN_FORMAT`).
- 게시글·댓글·문의는 `authorId`를, 상대가 보는 매칭 결과는 `targetId`를 유지합니다. 회원 정보는 회원 row에서 익명화합니다.

---

## ⚠️ 매칭 결과 특이사항 (가장 헷갈리는 부분)

`MATCHING_RESULTS` 행은 **register(보는 사람)** 와 **target(상대)** 두 회원을 가진다. 그래서 탈퇴 시 한 행을 두 사람이 공유한다.

- **register=본인** 행 → 내 매칭 목록 → **삭제**(`deleteByRegister`).
- **target=본인** 행 → 상대방의 매칭 목록 → 결과를 보존하고 조회 시 탈퇴 상태를 표시합니다.

> 과거에는 `deleteByMember`가 `register OR target` 양방향을 전부 soft delete해서 **상대방 매칭 결과까지 사라지는 문제**가 있었고, 위와 같이 분리(`deleteByRegister` + `anonymizeTarget`)로 수정했다.

> 참고: xroom도 두 사람 관계처럼 보이지만 `ownerEmail` 단일 소유라 단방향 삭제로 충분(상대 영향 없음). 양방향 공유 행은 **매칭 결과뿐**.

### 프론트 계약 (탈퇴 타겟 표시)

`GET /api/matching-results` 응답에서 타겟이 탈퇴 회원인 행은:

- `isWithdrawn = true` (`= targetMemberId == null`)
- `targetMemberId / targetName / targetNickname / profileImageUrl = null`
- 매칭 항목 자체(`matchingResultId`, `remainingDays`, `matchRate`, `claimed` 등)는 그대로 → 목록에서 사라지지 않음

→ 프론트는 `isWithdrawn === true`면 "탈퇴한 회원" placeholder로 렌더. (서버는 플래그+null만 제공, 표기는 프론트 처리. `docs/frontend-discussion.md` 2번 참조)

---

## 삭제 방식 요약 (soft vs hard)

- **hard delete** (`deleteWhere`, 물리 삭제)로 refresh token, 좋아요(Post/Comment Like), 수신 알림과 댓글 알림 설정을 정리합니다.
- **soft delete** (`deleted=true`)로 TargetInfo, 본인이 등록한 MatchingResult, Xroom·Memory·Media, 프로필 사진 row와 Member를 정리합니다.
- **익명화(update)**는 Member의 식별 정보에 적용합니다.
- **스토리지 파일 삭제**: 프로필 사진은 레코드 soft delete + 실제 파일(`deleteFiles`) 제거.
