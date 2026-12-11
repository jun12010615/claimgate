/* =====================================================================
 * CLAIMGATE 계정 생성 (SYSTEM으로 XEPDB1에 접속해서 실행)
 *   sqlplus system@localhost:1521/XEPDB1 @00_create_user.sql <비밀번호>
 * 비밀번호는 파일에 넣지 않고 실행 인자(&1)로 받는다.
 * ===================================================================== */
CREATE USER CLAIMGATE IDENTIFIED BY "&1"
  DEFAULT TABLESPACE USERS
  TEMPORARY TABLESPACE TEMP
  QUOTA UNLIMITED ON USERS;

/* 운영 계정에 DBA 권한을 주지 않는다: 앱에 필요한 최소 권한만 */
GRANT CREATE SESSION, CREATE TABLE, CREATE SEQUENCE, CREATE VIEW, CREATE PROCEDURE TO CLAIMGATE;
