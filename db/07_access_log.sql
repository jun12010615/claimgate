/*
 * 접속기록·로그인 이력 기능 추가 (Oracle 전용, 이미 01·02·06을 적재한 DB에 한 번만 실행)
 *   sqlplus claimgate/<pw>@localhost:1521/XEPDB1  →  set define off  →  @db/07_access_log.sql
 * 새로 구성하는 DB는 01_ddl.sql·02_seed.sql에 이미 반영돼 있으므로 실행하지 않는다.
 */

ALTER TABLE CM_JEOPSOK_LOG_H ADD (
       SUHAENG_GB     VARCHAR2(1)
     , DAESANG_INFO   VARCHAR2(1000)
     , RSLT_CNT       NUMBER(10)
     , RSLT_CD        NUMBER(6)
     , CHURI_MS       NUMBER(10)
);
CREATE INDEX IX_CM_JEOPSOK_LOG_H_01 ON CM_JEOPSOK_LOG_H (JEOPSOK_DT, USER_NO);

CREATE TABLE CM_LOGIN_H (
       LOGIN_SEQ      NUMBER(18)                NOT NULL
     , USER_NO        VARCHAR2(20)              NOT NULL
     , RSLT_CD        VARCHAR2(1)               NOT NULL
     , CLIENT_IP      VARCHAR2(45)
     , USER_AGENT     VARCHAR2(200)
     , LOGIN_DT       DATE          DEFAULT SYSDATE NOT NULL
     , CONSTRAINT PK_CM_LOGIN_H PRIMARY KEY (LOGIN_SEQ)
     , CONSTRAINT CK_CM_LOGIN_H_RSLT CHECK (RSLT_CD IN ('S', 'F', 'L', 'O'))
);
CREATE INDEX IX_CM_LOGIN_H_01 ON CM_LOGIN_H (USER_NO, LOGIN_DT);
CREATE INDEX IX_CM_LOGIN_H_02 ON CM_LOGIN_H (LOGIN_DT);
CREATE SEQUENCE SQ_CM_LOGIN_H START WITH 1 INCREMENT BY 1;

INSERT INTO CM_MENU_M (MENU_ID, UP_MENU_ID, MENU_NM, MENU_LVL, PGM_ID, FORM_URL, SORT_SEQ) VALUES ('CM01002', 'CM', '접속기록 조회',   2, 'cm01_002_t', 'cmmn::cm/cm01/cm01_002_t.xfdl', 2);
INSERT INTO CM_MENU_AUTH_M (MENU_ID, GWONHAN_CD) VALUES ('CM01002', '09');

COMMIT;
