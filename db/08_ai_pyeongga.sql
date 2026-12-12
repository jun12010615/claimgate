/*
 * AI 항목 평가 + AI 품질 현황 화면 추가 (Oracle 전용, 이미 01·02·06·07을 적재한 DB에 한 번만 실행)
 *   sqlplus claimgate/<pw>@localhost:1521/XEPDB1  →  set define off  →  @db/08_ai_pyeongga.sql
 * 새로 구성하는 DB는 01_ddl.sql·02_seed.sql에 이미 반영돼 있으므로 실행하지 않는다.
 */
/* ---------- AI 항목 평가 (담당자가 "도움됨/틀림"을 남김 → 프롬프트 버전별 품질 비교) ---------- */
CREATE TABLE SS_AI_PYEONGGA_M (
       GEOMTO_NO           NUMBER(10)              NOT NULL
     , ITEM_SEQ            NUMBER(3)               NOT NULL
     , USER_NO             VARCHAR2(20)            NOT NULL     /* 평가자 (한 사람이 항목마다 1개, 바꾸면 덮어씀) */
     , PYEONGGA_CD         VARCHAR2(2)             NOT NULL     /* SS050 01 도움됨, 02 틀림 */
     , PGM_ID              VARCHAR2(30)                         /* 평가한 화면 (ss01_001_t 사정사 / ss01_002_t 결재자) */
     , INS_DT              DATE          DEFAULT SYSDATE NOT NULL
     , UPD_DT              DATE
     , CONSTRAINT PK_SS_AI_PYEONGGA_M PRIMARY KEY (GEOMTO_NO, ITEM_SEQ, USER_NO)
     , CONSTRAINT FK_SS_AI_PYEONGGA_M_01 FOREIGN KEY (GEOMTO_NO, ITEM_SEQ) REFERENCES SS_AI_GEOMTO_D (GEOMTO_NO, ITEM_SEQ)
     , CONSTRAINT CK_SS_AI_PYEONGGA_M_CD CHECK (PYEONGGA_CD IN ('01', '02'))
);

COMMENT ON TABLE  SS_AI_PYEONGGA_M             IS 'AI 심사 보조 항목 평가';
COMMENT ON COLUMN SS_AI_PYEONGGA_M.PYEONGGA_CD IS '01 도움됨 / 02 틀림 (평가 취소는 행 삭제)';

INSERT INTO CM_CODE_C (GROUP_CD, COM_CD, CD_NM, SORT_SEQ) VALUES ('SS050', '01', '도움됨', 1);
INSERT INTO CM_CODE_C (GROUP_CD, COM_CD, CD_NM, SORT_SEQ) VALUES ('SS050', '02', '틀림',   2);

INSERT INTO CM_MENU_M (MENU_ID, UP_MENU_ID, MENU_NM, MENU_LVL, PGM_ID, FORM_URL, SORT_SEQ) VALUES ('SS01003', 'SS', 'AI 품질 현황',    2, 'ss01_003_t', 'ins::ss/ss01/ss01_003_t.xfdl',  3);
INSERT INTO CM_MENU_AUTH_M (MENU_ID, GWONHAN_CD) VALUES ('SS01003', '09');

COMMIT;
