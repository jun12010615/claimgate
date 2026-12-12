/*
 * AI 유사 사고 비교 추가 (Oracle 전용, 이미 01·02·06·07·08·09를 적재한 DB에 한 번만 실행)
 *   sqlplus claimgate/<pw>@localhost:1521/XEPDB1  →  set define off  →  @db/10_ai_bigyo.sql
 * 새로 구성하는 DB는 01_ddl.sql·02_seed.sql에 이미 반영돼 있으므로 실행하지 않는다.
 * 시연 데이터는 11_demo_bigyo.sql (같은 증권 과거 사고 2건 + 이번 사고 1건)
 */
ALTER TABLE SS_AI_GEOMTO_D ADD (
       BIGYO_SAGO_NO          VARCHAR2(15)
     , BIGYO_INYONG           VARCHAR2(1000)
     , BIGYO_INYONG_HWAGIN_YN CHAR(1)
);

COMMENT ON COLUMN SS_AI_GEOMTO_D.BIGYO_SAGO_NO IS '과거 사고 비교(04): 비교한 같은 증권의 과거 사고';
COMMENT ON COLUMN SS_AI_GEOMTO_D.BIGYO_INYONG IS '과거 사고 비교(04): 과거 사고 내용 원문 인용';
COMMENT ON COLUMN SS_AI_GEOMTO_D.BIGYO_INYONG_HWAGIN_YN IS '과거 인용이 그 과거 사고 원문에 실제로 있는지 (서버 확인)';

INSERT INTO CM_CODE_C (GROUP_CD, COM_CD, CD_NM, SORT_SEQ) VALUES ('SS030', '04', '과거 사고 비교', 4);

COMMIT;
