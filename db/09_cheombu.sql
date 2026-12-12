/*
 * 사고 첨부 서류 추가 (Oracle 전용, 이미 01·02·06·07·08을 적재한 DB에 한 번만 실행)
 *   sqlplus claimgate/<pw>@localhost:1521/XEPDB1  →  set define off  →  @db/09_cheombu.sql
 * 새로 구성하는 DB는 01_ddl.sql·02_seed.sql에 이미 반영돼 있으므로 실행하지 않는다.
 * 파일 자체는 globals.properties의 file.upload.dir 폴더에 저장된다 (DB에는 목록·해시만).
 */
/* ---------- 사고 첨부 서류 (진단서·영수증·사진 등). 파일은 디스크(file.upload.dir), 여기는 목록·무결성 정보 ---------- */
CREATE TABLE SG_CHEOMBU_M (
       CHEOMBU_NO          NUMBER(10)              NOT NULL
     , SAGO_NO             VARCHAR2(15)            NOT NULL
     , SEORYU_CD           VARCHAR2(2)             NOT NULL     /* SG040 서류 구분 */
     , FILE_NM             VARCHAR2(300)           NOT NULL     /* 올린 사람의 파일 이름 (표시·다운로드 이름으로만 씀) */
     , FILE_EXT            VARCHAR2(10)            NOT NULL
     , FILE_SIZE           NUMBER(12)              NOT NULL
     , SAVE_PATH           VARCHAR2(100)           NOT NULL     /* 저장 폴더 기준 상대 경로 yyyyMM/UUID (사용자 입력을 경로에 쓰지 않음) */
     , FILE_HASH           CHAR(64)                NOT NULL     /* SHA-256. 내려줄 때 다시 계산해 대조 → 손상·변조 감지 */
     , DEL_YN              CHAR(1)       DEFAULT 'N' NOT NULL   /* 삭제는 표시만 (증빙 보존) */
     , INS_ID              VARCHAR2(20)            NOT NULL
     , INS_DT              DATE          DEFAULT SYSDATE NOT NULL
     , INS_PGM             VARCHAR2(30)
     , DEL_ID              VARCHAR2(20)
     , DEL_DT              DATE
     , CONSTRAINT PK_SG_CHEOMBU_M PRIMARY KEY (CHEOMBU_NO)
     , CONSTRAINT FK_SG_CHEOMBU_M_01 FOREIGN KEY (SAGO_NO) REFERENCES SG_SAGO_M (SAGO_NO)
     , CONSTRAINT CK_SG_CHEOMBU_M_DEL CHECK (DEL_YN IN ('Y', 'N'))
);

CREATE INDEX IX_SG_CHEOMBU_M_01 ON SG_CHEOMBU_M (SAGO_NO, DEL_YN);
CREATE SEQUENCE SQ_SG_CHEOMBU START WITH 1 INCREMENT BY 1;

COMMENT ON TABLE  SG_CHEOMBU_M           IS '사고 첨부 서류';
COMMENT ON COLUMN SG_CHEOMBU_M.SAVE_PATH IS '실제 위치 = file.upload.dir + / + SAVE_PATH';

INSERT INTO CM_CODE_C (GROUP_CD, COM_CD, CD_NM, SORT_SEQ) VALUES ('SG040', '01', '진단서', 1);
INSERT INTO CM_CODE_C (GROUP_CD, COM_CD, CD_NM, SORT_SEQ) VALUES ('SG040', '02', '진료비 영수증', 2);
INSERT INTO CM_CODE_C (GROUP_CD, COM_CD, CD_NM, SORT_SEQ) VALUES ('SG040', '03', '사고 사진', 3);
INSERT INTO CM_CODE_C (GROUP_CD, COM_CD, CD_NM, SORT_SEQ) VALUES ('SG040', '04', '수리 견적서', 4);
INSERT INTO CM_CODE_C (GROUP_CD, COM_CD, CD_NM, SORT_SEQ) VALUES ('SG040', '05', '사고 증명(경찰·소방)', 5);
INSERT INTO CM_CODE_C (GROUP_CD, COM_CD, CD_NM, SORT_SEQ) VALUES ('SG040', '99', '기타', 9);

COMMIT;
