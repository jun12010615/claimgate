/*
 * 사용자 관리·비밀번호 변경 기능 추가 (Oracle 전용, 이미 01·02를 적재한 DB에 한 번만 실행)
 *   sqlplus claimgate/<pw>@localhost:1521/XEPDB1  →  set define off  →  @db/06_user_admin.sql
 * 새로 구성하는 DB는 01_ddl.sql·02_seed.sql에 이미 반영돼 있으므로 실행하지 않는다.
 */

ALTER TABLE CM_USER_M ADD (
       PW_CHG_REQ_YN  CHAR(1)       DEFAULT 'N' NOT NULL
     , PW_CHG_DT      DATE
     , VERSION_NO     NUMBER(10)    DEFAULT 0   NOT NULL
);

INSERT INTO CM_MENU_M (MENU_ID, UP_MENU_ID, MENU_NM, MENU_LVL, PGM_ID, FORM_URL, SORT_SEQ) VALUES ('CM',      NULL, '시스템관리',      1, NULL,         NULL,                            9);
INSERT INTO CM_MENU_M (MENU_ID, UP_MENU_ID, MENU_NM, MENU_LVL, PGM_ID, FORM_URL, SORT_SEQ) VALUES ('CM01001', 'CM', '사용자 관리',     2, 'cm01_001_t', 'cmmn::cm/cm01/cm01_001_t.xfdl', 1);
INSERT INTO CM_MENU_AUTH_M (MENU_ID, GWONHAN_CD) VALUES ('CM01001', '09');

COMMIT;
