/* =====================================================================
 * ClaimGate DDL
 *  - Oracle 21c XE 기준. 단위 테스트(H2 Oracle 모드)도 이 파일을 그대로 실행한다.
 *    → PL/SQL(함수·프로시저)은 이 파일에 넣지 않는다 (03_function.sql)
 *  - 스키마는 단일 계정(CLAIMGATE). 업무 구분은 테이블 접두어(CM/GY/SG/SS/JG)로 한다.
 *  - 감사 컬럼 INS_ID/UPD_ID는 서버 세션 사용자만 넣는다 (클라이언트 값 금지)
 * ===================================================================== */

/* ---------- 공통코드 ---------- */
CREATE TABLE CM_CODE_C (
       GROUP_CD       VARCHAR2(10)              NOT NULL
     , COM_CD         VARCHAR2(20)              NOT NULL
     , CD_NM          VARCHAR2(100)             NOT NULL
     , SORT_SEQ       NUMBER(5)     DEFAULT 0   NOT NULL
     , SAYONG_YN      CHAR(1)       DEFAULT 'Y' NOT NULL
     , INS_ID         VARCHAR2(20)
     , INS_DT         DATE          DEFAULT SYSDATE
     , INS_PGM        VARCHAR2(30)
     , UPD_ID         VARCHAR2(20)
     , UPD_DT         DATE          DEFAULT SYSDATE
     , UPD_PGM        VARCHAR2(30)
     , CONSTRAINT PK_CM_CODE_C PRIMARY KEY (GROUP_CD, COM_CD)
     , CONSTRAINT CK_CM_CODE_C_YN CHECK (SAYONG_YN IN ('Y', 'N'))
);

/* ---------- 사용자 ---------- */
CREATE TABLE CM_USER_M (
       USER_NO        VARCHAR2(20)              NOT NULL
     , USER_NM        VARCHAR2(50)              NOT NULL
     , PASSWORD_HASH  VARCHAR2(100)             NOT NULL      /* BCrypt */
     , GWONHAN_CD     VARCHAR2(2)               NOT NULL      /* CM010 */
     , TEAM_CD        VARCHAR2(10)                            /* CM020 */
     , LOGIN_FAIL_CNT NUMBER(2)     DEFAULT 0   NOT NULL      /* 5회 이상이면 잠금 */
     , LAST_LOGIN_DT  DATE
     , PW_CHG_REQ_YN  CHAR(1)       DEFAULT 'N' NOT NULL      /* Y: 임시 비밀번호 → 다음 로그인 때 변경 강제 */
     , PW_CHG_DT      DATE                                    /* 마지막 비밀번호 변경일 */
     , SAYONG_YN      CHAR(1)       DEFAULT 'Y' NOT NULL
     , VERSION_NO     NUMBER(10)    DEFAULT 0   NOT NULL      /* 관리자 변경·비밀번호 변경마다 +1 (낙관적 락 + 기존 세션 무효화) */
     , INS_ID         VARCHAR2(20)
     , INS_DT         DATE          DEFAULT SYSDATE
     , INS_PGM        VARCHAR2(30)
     , UPD_ID         VARCHAR2(20)
     , UPD_DT         DATE          DEFAULT SYSDATE
     , UPD_PGM        VARCHAR2(30)
     , CONSTRAINT PK_CM_USER_M PRIMARY KEY (USER_NO)
);

/* ---------- 메뉴 / 메뉴 권한 ---------- */
CREATE TABLE CM_MENU_M (
       MENU_ID        VARCHAR2(20)              NOT NULL
     , UP_MENU_ID     VARCHAR2(20)
     , MENU_NM        VARCHAR2(100)             NOT NULL
     , MENU_LVL       NUMBER(2)                 NOT NULL
     , PGM_ID         VARCHAR2(30)                            /* 화면 ID */
     , FORM_URL       VARCHAR2(200)                           /* ins::sg/sg01/sg01_001_t.xfdl */
     , SORT_SEQ       NUMBER(5)     DEFAULT 0   NOT NULL
     , SAYONG_YN      CHAR(1)       DEFAULT 'Y' NOT NULL
     , CONSTRAINT PK_CM_MENU_M PRIMARY KEY (MENU_ID)
);

CREATE TABLE CM_MENU_AUTH_M (
       MENU_ID        VARCHAR2(20)              NOT NULL
     , GWONHAN_CD     VARCHAR2(2)               NOT NULL
     , CONSTRAINT PK_CM_MENU_AUTH_M PRIMARY KEY (MENU_ID, GWONHAN_CD)
);

/* ---------- 개인정보 접속기록 (누가, 언제, 어디서, 어떤 화면에서, 누구의 정보를, 무엇을 했나) ----------
 * 개인정보 안전성 확보조치 기준의 접속기록 항목: 계정 / 접속일시 / 접속지 / 처리한 정보주체 / 수행업무
 * 앱에는 이 테이블을 UPDATE·DELETE하는 SQL이 없다 (위·변조 방지, 1년 이상 보관) */
CREATE TABLE CM_JEOPSOK_LOG_H (
       LOG_SEQ        NUMBER(18)                NOT NULL
     , USER_NO        VARCHAR2(20)              NOT NULL
     , PGM_ID         VARCHAR2(30)
     , REQ_URL        VARCHAR2(200)             NOT NULL
     , SUHAENG_GB     VARCHAR2(1)                             /* R 조회 / W 변경 / A AI 요청 / D 파일 다운로드 */
     , JOHOE_JOGEON   VARCHAR2(1000)                          /* 요청 조건 (이름·연락처 마스킹, 비밀번호 제외) */
     , DAESANG_INFO   VARCHAR2(1000)                          /* 처리한 정보주체 (사고번호·사번, 최대 20개 + 외 N건) */
     , RSLT_CNT       NUMBER(10)                              /* 응답 행 수 (대량 조회 점검용) */
     , RSLT_CD        NUMBER(6)                               /* 0 정상 / -111 업무오류 / -403 권한 없어 차단(기록 전용) / -1 서버오류 */
     , CLIENT_IP      VARCHAR2(45)
     , CHURI_MS       NUMBER(10)                              /* 처리 시간 */
     , JEOPSOK_DT     DATE          DEFAULT SYSDATE NOT NULL
     , CONSTRAINT PK_CM_JEOPSOK_LOG_H PRIMARY KEY (LOG_SEQ)
);
CREATE INDEX IX_CM_JEOPSOK_LOG_H_01 ON CM_JEOPSOK_LOG_H (JEOPSOK_DT, USER_NO);
CREATE SEQUENCE SQ_CM_JEOPSOK_LOG START WITH 1 INCREMENT BY 1;

/* ---------- 로그인 이력 (성공·실패·잠김·로그아웃. 없는 사번으로 시도한 것도 입력값 그대로 기록) ---------- */
CREATE TABLE CM_LOGIN_H (
       LOGIN_SEQ      NUMBER(18)                NOT NULL
     , USER_NO        VARCHAR2(20)              NOT NULL      /* 입력한 사번 (20바이트까지) */
     , RSLT_CD        VARCHAR2(1)               NOT NULL      /* S 성공 / F 실패 / L 잠김 / O 로그아웃 */
     , CLIENT_IP      VARCHAR2(45)
     , USER_AGENT     VARCHAR2(200)
     , LOGIN_DT       DATE          DEFAULT SYSDATE NOT NULL
     , CONSTRAINT PK_CM_LOGIN_H PRIMARY KEY (LOGIN_SEQ)
     , CONSTRAINT CK_CM_LOGIN_H_RSLT CHECK (RSLT_CD IN ('S', 'F', 'L', 'O'))
);
CREATE INDEX IX_CM_LOGIN_H_01 ON CM_LOGIN_H (USER_NO, LOGIN_DT);
CREATE INDEX IX_CM_LOGIN_H_02 ON CM_LOGIN_H (LOGIN_DT);
CREATE SEQUENCE SQ_CM_LOGIN_H START WITH 1 INCREMENT BY 1;

/* ---------- 보험 계약 (증권). 접수 시 증권 유효성 검증 + Gate 1 룰(계약일, 보장한도)에 사용 ---------- */
CREATE TABLE GY_GYEYAK_M (
       JEUNGGWON_NO      VARCHAR2(20)             NOT NULL     /* 증권번호 */
     , SANGPUM_GB        VARCHAR2(2)              NOT NULL     /* 상품구분 = 사고유형 SG020 */
     , GYEYAKJA_NM       VARCHAR2(50)             NOT NULL     /* 계약자 */
     , PIBOHEOMJA_NM     VARCHAR2(50)             NOT NULL     /* 피보험자 */
     , GYEYAK_DT         CHAR(8)                  NOT NULL     /* 계약일 */
     , BOJANG_START_DT   CHAR(8)                  NOT NULL     /* 보장 시작일 */
     , BOJANG_END_DT     CHAR(8)                  NOT NULL     /* 보장 종료일 */
     , BOJANG_HANDO_AMT  NUMBER(15)               NOT NULL     /* 보장한도 (원) */
     , INS_ID            VARCHAR2(20)
     , INS_DT            DATE          DEFAULT SYSDATE
     , INS_PGM           VARCHAR2(30)
     , UPD_ID            VARCHAR2(20)
     , UPD_DT            DATE          DEFAULT SYSDATE
     , UPD_PGM           VARCHAR2(30)
     , CONSTRAINT PK_GY_GYEYAK_M PRIMARY KEY (JEUNGGWON_NO)
     , CONSTRAINT CK_GY_GYEYAK_M_DT  CHECK (BOJANG_START_DT <= BOJANG_END_DT)
     , CONSTRAINT CK_GY_GYEYAK_M_AMT CHECK (BOJANG_HANDO_AMT > 0)
);

/* ---------- Gate 1: 사기 의심 룰 (임계값·점수를 테이블로 → 배포 없이 운영자가 조정) ---------- */
CREATE TABLE SG_UISIM_RULE_C (
       RULE_CD           VARCHAR2(10)             NOT NULL     /* R01, R02 ... */
     , RULE_NM           VARCHAR2(100)            NOT NULL
     , RULE_DESC         VARCHAR2(500)
     , JEOMSU            NUMBER(3)                NOT NULL     /* 해당 시 점수 */
     , GIJUN_VAL1        NUMBER(15)                            /* 임계값 1 (룰마다 의미 다름, RULE_DESC 참고) */
     , GIJUN_VAL2        NUMBER(15)                            /* 임계값 2 */
     , SAYONG_YN         CHAR(1)       DEFAULT 'Y' NOT NULL
     , INS_ID            VARCHAR2(20)
     , INS_DT            DATE          DEFAULT SYSDATE
     , INS_PGM           VARCHAR2(30)
     , UPD_ID            VARCHAR2(20)
     , UPD_DT            DATE          DEFAULT SYSDATE
     , UPD_PGM           VARCHAR2(30)
     , CONSTRAINT PK_SG_UISIM_RULE_C PRIMARY KEY (RULE_CD)
     , CONSTRAINT CK_SG_UISIM_RULE_C_JEOMSU CHECK (JEOMSU BETWEEN 0 AND 100)
);

/* ---------- 사고 접수 ---------- */
CREATE TABLE SG_SAGO_M (
       SAGO_NO           VARCHAR2(15)             NOT NULL     /* SG + YYYYMMDD + 5자리 */
     , JEUNGGWON_NO      VARCHAR2(20)             NOT NULL     /* 증권번호 */
     , PIBOHEOMJA_NM     VARCHAR2(50)             NOT NULL     /* 피보험자명 */
     , PIBOHEOMJA_TEL    VARCHAR2(20)                          /* 연락처 (화면에는 마스킹) */
     , SAGO_DT           CHAR(8)                  NOT NULL     /* 사고일자 */
     , JEOPSU_DT         CHAR(8)                  NOT NULL     /* 접수일자 */
     , SAGO_YUHYEONG_CD  VARCHAR2(2)              NOT NULL     /* SG020 */
     , SAGO_NAEYONG      VARCHAR2(1000)
     , CHEONGGU_AMT      NUMBER(15)    DEFAULT 0  NOT NULL     /* 청구금액 (원) */
     , SANGTAE_CD        VARCHAR2(2)   DEFAULT '10' NOT NULL   /* SG010 */
     , DAMDANG_NO        VARCHAR2(20)                          /* 배정 손해사정사 */
     , BAEJEONG_DT       DATE
     , UISIM_JEOMSU      NUMBER(3)     DEFAULT 0  NOT NULL     /* Gate 1 의심 점수 합 */
     , UISIM_DEUNGGEUP_CD CHAR(1)      DEFAULT 'L' NOT NULL    /* SG030 L 정상, M 주의, H 고위험 */
     , VERSION_NO        NUMBER(10)    DEFAULT 0  NOT NULL     /* 낙관적 락 */
     , INS_ID            VARCHAR2(20)
     , INS_DT            DATE          DEFAULT SYSDATE
     , INS_PGM           VARCHAR2(30)
     , UPD_ID            VARCHAR2(20)
     , UPD_DT            DATE          DEFAULT SYSDATE
     , UPD_PGM           VARCHAR2(30)
     , CONSTRAINT PK_SG_SAGO_M PRIMARY KEY (SAGO_NO)
     , CONSTRAINT FK_SG_SAGO_M_01 FOREIGN KEY (JEUNGGWON_NO) REFERENCES GY_GYEYAK_M (JEUNGGWON_NO)
     , CONSTRAINT CK_SG_SAGO_M_AMT CHECK (CHEONGGU_AMT >= 0)
     , CONSTRAINT CK_SG_SAGO_M_DT  CHECK (SAGO_DT <= JEOPSU_DT)
     , CONSTRAINT CK_SG_SAGO_M_UISIM CHECK (UISIM_DEUNGGEUP_CD IN ('L', 'M', 'H'))
);
/* R02 반복 청구 조회용 */
CREATE INDEX IX_SG_SAGO_M_03 ON SG_SAGO_M (JEUNGGWON_NO, SAGO_DT);
CREATE INDEX IX_SG_SAGO_M_01 ON SG_SAGO_M (SANGTAE_CD, JEOPSU_DT);
CREATE INDEX IX_SG_SAGO_M_02 ON SG_SAGO_M (DAMDANG_NO, SANGTAE_CD);
CREATE SEQUENCE SQ_SG_SAGO START WITH 1 INCREMENT BY 1;

COMMENT ON TABLE  SG_SAGO_M            IS '사고 접수 마스터';
COMMENT ON COLUMN SG_SAGO_M.VERSION_NO IS '수정할 때마다 +1. 조회 시점 버전과 다르면 저장 거부';

/* ---------- Gate 1: 룰 평가 결과 (룰별 점수 + 근거 문장). 접수 내용이 바뀌면 다시 평가 ---------- */
CREATE TABLE SG_UISIM_H (
       SAGO_NO           VARCHAR2(15)             NOT NULL
     , RULE_CD           VARCHAR2(10)             NOT NULL
     , JEOMSU            NUMBER(3)                NOT NULL
     , GEUNGEO           VARCHAR2(500)            NOT NULL     /* 근거: "계약 후 12일 만에 발생한 사고" */
     , PYEONGGA_DT       DATE          DEFAULT SYSDATE NOT NULL
     , CONSTRAINT PK_SG_UISIM_H PRIMARY KEY (SAGO_NO, RULE_CD)
     , CONSTRAINT FK_SG_UISIM_H_01 FOREIGN KEY (SAGO_NO) REFERENCES SG_SAGO_M (SAGO_NO)
     , CONSTRAINT FK_SG_UISIM_H_02 FOREIGN KEY (RULE_CD) REFERENCES SG_UISIM_RULE_C (RULE_CD)
);

/* ---------- 심사 (사고 1건당 1건) ---------- */
CREATE TABLE SS_SIMSA_M (
       SAGO_NO             VARCHAR2(15)            NOT NULL
     , SONHAE_AMT          NUMBER(15)    DEFAULT 0 NOT NULL    /* 손해액 */
     , JAGI_BUDAM_AMT      NUMBER(15)    DEFAULT 0 NOT NULL    /* 자기부담금 */
     , JIGEUP_YEJEONG_AMT  NUMBER(15)    DEFAULT 0 NOT NULL    /* 지급예정액 = 손해액 - 자기부담금 (서버 계산) */
     , SIMSA_GYEOLGWA_CD   VARCHAR2(2)                         /* SS010 01 지급, 02 부지급 */
     , SIMSA_UIGYEON       VARCHAR2(2000)                      /* 심사의견 */
     , SIMSA_ID            VARCHAR2(20)                        /* 심사자 */
     , SIMSA_DT            DATE
     , UISIM_HWAGIN_SAYU   VARCHAR2(1000)                      /* Gate 1 고위험 건 결재 시 확인 사유 (필수) */
     , GYEOLJAE_ID         VARCHAR2(20)                        /* 결재자 (심사자와 달라야 함) */
     , GYEOLJAE_DT         DATE
     , INS_ID              VARCHAR2(20)
     , INS_DT              DATE          DEFAULT SYSDATE
     , INS_PGM             VARCHAR2(30)
     , UPD_ID              VARCHAR2(20)
     , UPD_DT              DATE          DEFAULT SYSDATE
     , UPD_PGM             VARCHAR2(30)
     , CONSTRAINT PK_SS_SIMSA_M PRIMARY KEY (SAGO_NO)
     , CONSTRAINT FK_SS_SIMSA_M_01 FOREIGN KEY (SAGO_NO) REFERENCES SG_SAGO_M (SAGO_NO)
     , CONSTRAINT CK_SS_SIMSA_M_AMT CHECK (JIGEUP_YEJEONG_AMT >= 0 AND JAGI_BUDAM_AMT >= 0)
     , CONSTRAINT CK_SS_SIMSA_M_4EYES CHECK (GYEOLJAE_ID IS NULL OR GYEOLJAE_ID <> SIMSA_ID)
);

/* ---------- 상태 이력 (모든 상태 전이 기록) ---------- */
CREATE TABLE SS_SANGTAE_H (
       SAGO_NO             VARCHAR2(15)            NOT NULL
     , HIST_SEQ            NUMBER(5)               NOT NULL
     , BEFORE_SANGTAE_CD   VARCHAR2(2)
     , AFTER_SANGTAE_CD    VARCHAR2(2)             NOT NULL
     , SAYU                VARCHAR2(500)                       /* 반려·재배정 사유 */
     , CHURI_ID            VARCHAR2(20)            NOT NULL
     , CHURI_DT            DATE          DEFAULT SYSDATE NOT NULL
     , CHURI_PGM           VARCHAR2(30)
     , CONSTRAINT PK_SS_SANGTAE_H PRIMARY KEY (SAGO_NO, HIST_SEQ)
);

/* ---------- 지급 (사고 1건당 1건, 멱등키) ---------- */
CREATE TABLE JG_JIGEUP_M (
       JIGEUP_NO           VARCHAR2(15)            NOT NULL     /* JG + YYYYMMDD + 5자리 */
     , SAGO_NO             VARCHAR2(15)            NOT NULL
     , IDEM_KEY            VARCHAR2(64)            NOT NULL     /* 멱등키 (재시도·더블클릭 방지) */
     , JIGEUP_AMT          NUMBER(15)              NOT NULL
     , EUNHAENG_CD         VARCHAR2(3)                          /* CM030 */
     , GYEJWA_NO           VARCHAR2(30)                         /* 화면·로그에는 마스킹 */
     , YEGEUMJU_NM         VARCHAR2(50)
     , JIGEUP_SANGTAE_CD   VARCHAR2(2)   DEFAULT '01' NOT NULL  /* JG010 */
     , JISI_DT             DATE          DEFAULT SYSDATE NOT NULL
     , WANRYO_DT           DATE                                 /* 대사 일치로 지급완료 확정한 시각 */
     , YOCHEONG_DT         CHAR(8)                              /* 은행 전송일 = 대사 기준일 */
     , INS_ID              VARCHAR2(20)
     , INS_DT              DATE          DEFAULT SYSDATE
     , INS_PGM             VARCHAR2(30)
     , UPD_ID              VARCHAR2(20)
     , UPD_DT              DATE          DEFAULT SYSDATE
     , UPD_PGM             VARCHAR2(30)
     , CONSTRAINT PK_JG_JIGEUP_M PRIMARY KEY (JIGEUP_NO)
     , CONSTRAINT UK_JG_JIGEUP_M_SAGO UNIQUE (SAGO_NO)
     , CONSTRAINT UK_JG_JIGEUP_M_IDEM UNIQUE (IDEM_KEY)
     , CONSTRAINT FK_JG_JIGEUP_M_01 FOREIGN KEY (SAGO_NO) REFERENCES SG_SAGO_M (SAGO_NO)
     , CONSTRAINT CK_JG_JIGEUP_M_AMT CHECK (JIGEUP_AMT > 0)
);
CREATE INDEX IX_JG_JIGEUP_M_01 ON JG_JIGEUP_M (YOCHEONG_DT);
CREATE INDEX IX_JG_JIGEUP_M_02 ON JG_JIGEUP_M (JIGEUP_SANGTAE_CD);
CREATE SEQUENCE SQ_JG_JIGEUP START WITH 1 INCREMENT BY 1;

/* ---------- 은행 처리결과 (모의 은행 연동 결과 적재) ----------
 * JIGEUP_NO에 FK를 걸지 않는다: 은행은 우리가 모르는 지급번호를 보낼 수도 있고,
 * 그런 건을 거부하지 않고 받아 두어야 대사에서 '지급지시누락'으로 잡을 수 있다.
 */
CREATE TABLE JG_EUNHAENG_RSLT_M (
       GEORAE_NO           VARCHAR2(30)            NOT NULL     /* 은행 거래번호 */
     , JIGEUP_NO           VARCHAR2(15)            NOT NULL
     , CHEORI_AMT          NUMBER(15)              NOT NULL
     , CHEORI_DT           CHAR(8)                 NOT NULL
     , RSLT_CD             VARCHAR2(2)             NOT NULL     /* 00 성공, 그 외 실패 */
     , INS_DT              DATE          DEFAULT SYSDATE
     , CONSTRAINT PK_JG_EUNHAENG_RSLT_M PRIMARY KEY (GEORAE_NO)
);
CREATE INDEX IX_JG_EUNHAENG_RSLT_M_01 ON JG_EUNHAENG_RSLT_M (CHEORI_DT, JIGEUP_NO);

/* ---------- 일일 대사 실행 (기준일당 1행: 요약 + 같은 날짜 재실행 직렬화용 잠금 행) ---------- */
CREATE TABLE JG_DAESA_M (
       DAESA_DT            CHAR(8)                 NOT NULL
     , CHONG_CNT           NUMBER(7)     DEFAULT 0 NOT NULL     /* 대사 대상 건수 */
     , ILCHI_CNT           NUMBER(7)     DEFAULT 0 NOT NULL     /* 일치 */
     , ICHANG_CNT          NUMBER(7)     DEFAULT 0 NOT NULL     /* 이상 (일치 외 전부) */
     , SILHAENG_CNT        NUMBER(5)     DEFAULT 0 NOT NULL     /* 실행 횟수 (재실행 포함) */
     , SILHAENG_ID         VARCHAR2(20)                         /* 실행자 (배치는 BATCH) */
     , SILHAENG_DT         DATE
     , SILHAENG_PGM        VARCHAR2(30)
     , CONSTRAINT PK_JG_DAESA_M PRIMARY KEY (DAESA_DT)
);

/* ---------- 일일 대사 결과 (재실행 시 기준일 단위로 지우고 다시 쓴다) ---------- */
CREATE TABLE JG_DAESA_H (
       DAESA_DT            CHAR(8)                 NOT NULL
     , JIGEUP_NO           VARCHAR2(15)            NOT NULL
     , JISI_AMT            NUMBER(15)                           /* 지급지시 금액 (지시 없으면 NULL) */
     , CHEORI_AMT          NUMBER(15)                           /* 은행 처리 금액 합 (결과 없으면 NULL) */
     , GEORAE_CNT          NUMBER(3)     DEFAULT 0 NOT NULL     /* 은행 결과 건수 (2 이상이면 중복 처리) */
     , DAESA_GYEOLGWA_CD   VARCHAR2(2)             NOT NULL     /* JG020 */
     , INS_DT              DATE          DEFAULT SYSDATE
     , CONSTRAINT PK_JG_DAESA_H PRIMARY KEY (DAESA_DT, JIGEUP_NO)
);

/* =====================================================================
 * AI 심사 보조 (권고만 한다. 상태·금액·결재는 바꾸지 않음)
 *  - 요청 1번 = 마스터 1행 (실패·거절도 남김 → 감사 기록)
 *  - 같은 입력(INPUT_HASH)으로 성공한 결과가 있으면 다시 부르지 않음 (비용·결과 재현성)
 * ===================================================================== */
CREATE TABLE SS_AI_GEOMTO_M (
       GEOMTO_NO           NUMBER(10)              NOT NULL
     , SAGO_NO             VARCHAR2(15)            NOT NULL
     , RSLT_CD             VARCHAR2(2)             NOT NULL     /* SS020 01 완료, 02 실패, 03 응답거절 */
     , MODEL_ID            VARCHAR2(50)                         /* 실제 응답한 모델 (fallback 포함) */
     , PROMPT_VER          VARCHAR2(20)            NOT NULL     /* 프롬프트 버전 (바꾸면 결과도 바뀜) */
     , INPUT_HASH          CHAR(64)                NOT NULL     /* 보낸 입력(마스킹 후)의 SHA-256 */
     , YOYAK               VARCHAR2(2000)                       /* 사고 요약 */
     , UIGYEON_CHOAN       VARCHAR2(4000)                       /* 심사의견 초안 (사람이 고쳐 쓰는 출발점) */
     , IN_TOKEN_CNT        NUMBER(8)
     , OUT_TOKEN_CNT       NUMBER(8)
     , SOYO_MS             NUMBER(8)                            /* 응답 시간 */
     , ORYU_MSG            VARCHAR2(500)                        /* 실패 사유 (사용자용, 키·원문 없음) */
     , INS_ID              VARCHAR2(20)            NOT NULL
     , INS_DT              DATE          DEFAULT SYSDATE NOT NULL
     , INS_PGM             VARCHAR2(30)
     , CONSTRAINT PK_SS_AI_GEOMTO_M PRIMARY KEY (GEOMTO_NO)
     , CONSTRAINT FK_SS_AI_GEOMTO_M_01 FOREIGN KEY (SAGO_NO) REFERENCES SG_SAGO_M (SAGO_NO)
);

CREATE INDEX IX_SS_AI_GEOMTO_M_01 ON SS_AI_GEOMTO_M (SAGO_NO, INPUT_HASH);
CREATE INDEX IX_SS_AI_GEOMTO_M_02 ON SS_AI_GEOMTO_M (INS_DT);
CREATE SEQUENCE SQ_SS_AI_GEOMTO START WITH 1 INCREMENT BY 1;

/* ---------- AI 검토 항목 (확인 필요 사항 / 추가 서류 / 청구인 확인 질문) ---------- */
CREATE TABLE SS_AI_GEOMTO_D (
       GEOMTO_NO           NUMBER(10)              NOT NULL
     , ITEM_SEQ            NUMBER(3)               NOT NULL
     , GUBUN_CD            VARCHAR2(2)             NOT NULL     /* SS030 */
     , JUNGYODO_CD         VARCHAR2(1)                          /* SS040 H/M/L (확인 필요 사항만) */
     , NAEYONG             VARCHAR2(1000)          NOT NULL
     , INYONG              VARCHAR2(1000)                       /* 근거로 든 사고 내용 원문 */
     , INYONG_HWAGIN_YN    CHAR(1)                              /* 인용이 원문에 실제로 있는지 서버가 확인 */
     , BIGYO_SAGO_NO       VARCHAR2(15)                         /* 과거 사고 비교(04): 비교한 같은 증권의 과거 사고 */
     , BIGYO_INYONG        VARCHAR2(1000)                       /* 과거 사고 비교(04): 과거 사고 내용 원문 인용 */
     , BIGYO_INYONG_HWAGIN_YN CHAR(1)                           /* 과거 인용이 그 과거 사고 원문에 있는지 */
     , CONSTRAINT PK_SS_AI_GEOMTO_D PRIMARY KEY (GEOMTO_NO, ITEM_SEQ)
     , CONSTRAINT FK_SS_AI_GEOMTO_D_01 FOREIGN KEY (GEOMTO_NO) REFERENCES SS_AI_GEOMTO_M (GEOMTO_NO)
);

COMMENT ON TABLE  SS_AI_GEOMTO_D                  IS 'AI 심사 보조 항목';
COMMENT ON COLUMN SS_AI_GEOMTO_D.INYONG_HWAGIN_YN IS 'N이면 AI가 원문에 없는 문장을 근거로 댄 것 (화면에 경고)';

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
