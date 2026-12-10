-- =====================================================================
-- 2026-12-10 point·discount table 제거
-- 대상: point table이 남아 있는 기존 DB.
-- 신규 DB는 script/ddl.sql로 schema를 생성한다.
--
-- 새 코드 배포 후 탈퇴 batch와 주요 API smoke를 통과한 경우에만 실행한다.
-- 이전 코드는 탈퇴 batch에서 MEMBER_POINTS를 삭제하므로 DROP을 먼저 실행하면 실패한다.
-- 실행 직전에 아래 COUNT(*)를 별도로 조회해 table별 row 수를 확인한다.
--
-- SELECT COUNT(*) FROM POINT_HISTORIES;
-- SELECT COUNT(*) FROM MEMBER_POINTS;
-- SELECT COUNT(*) FROM POINT_PRODUCTS;
-- SELECT COUNT(*) FROM AMOUNT_DISCOUNT_POLICIES;
-- SELECT COUNT(*) FROM PERCENT_DISCOUNT_POLICIES;
-- SELECT COUNT(*) FROM DISCOUNT_POLICIES;
-- =====================================================================

DROP TABLE IF EXISTS POINT_HISTORIES;
DROP TABLE IF EXISTS MEMBER_POINTS;
DROP TABLE IF EXISTS POINT_PRODUCTS;
DROP TABLE IF EXISTS AMOUNT_DISCOUNT_POLICIES;
DROP TABLE IF EXISTS PERCENT_DISCOUNT_POLICIES;
DROP TABLE IF EXISTS DISCOUNT_POLICIES;
