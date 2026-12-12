# ClaimGate — Claude Code 작업 인계

> 이 파일과 `CLAUDE.local.md`(비공개, gitignore)만 읽으면 다음 세션에서 바로 이어서 작업할 수 있게 정리한 문서.
> 마지막 갱신: 2026-12-12 (사용자 관리·접속기록·홈 "내 할 일"·결재 화면 AI 결과 조회·AI 평가/품질 현황·첨부 서류 추가)
> 사람이 처음 볼 때는 **`README.md`** 가 사용 설명서(누구를 위한·기능·역할별 사용법·10분 따라 하기·SQL 팁). 이 파일은 개발 인계용.

---

## 1. 한눈에

**보험금이 나가기 전 반드시 거치는 두 개의 관문**을 구현한 사고보험금 심사·지급 백오피스.

**누가 쓰나**: 보험사·손해사정 회사 직원 4역할 (고객용 아님, 사내 시스템)

| 역할 (권한코드) | 하는 일 | 메뉴 | 계정 |
|---|---|---|---|
| 접수담당 (01) | 사고 접수·수정·접수취소 | 사고 접수·배정 | `R0001` |
| 손해사정사 (02) | 배정 건 심사 시작·손해액 산정·결재요청, **✦ AI 심사 보조** | 심사 등록 | `A0001` `A0002`(T1) `A0003`(T2) |
| 심사팀장 (03) | 자기 팀 사정사에게 배정, 자기 팀 건 승인·반려, **사정사가 받은 AI 결과 조회** | 사고 접수·배정, 심사 결재, 지급 현황(조회) | `M0001` `M0002`(T1) |
| 관리자 (09) | 은행 전송·모의 은행·대사 실행, 전체 조회, **사용자 관리**, **AI 품질 현황** | 전부 | `Z0001` |

| 관문 | 막는 것 | 구현 |
|---|---|---|
| **Gate 1** 의심 청구 | 잘못 나가는 돈 (사기·과다 청구) | 룰 엔진(R01 계약 직후 사고 / R02 반복 청구 / R03 고액 청구) → 점수·등급·근거 저장. 고위험(H) 건은 결재 시 확인 사유 필수 (결재 화면에서 확인) |
| **AI 심사 보조** (권고만) | 사람이 놓치는 글 속의 의심 | Claude API(공식 Java SDK, 구조화 출력)로 사고 서술의 모순·추가 서류·확인 질문·의견 초안 제안 + **같은 증권 과거 사고와 비교**(반복·진술 모순). 개인정보 마스킹 후 전송, AI 인용을 원문과 대조(환각 표시), 같은 입력 캐시·일일 한도, 실패해도 업무 계속, 상태·금액은 절대 안 바꿈 |
| **Gate 2** 정확히 한 번 | 두 번 나가는 돈 (중복 지급) | 멱등키 UNIQUE + 사고당 지급 1건 UNIQUE + 상태 조건부 UPDATE + **일일 대사**(지급지시 ↔ 은행 결과, 6가지 판정, 일치만 지급완료 확정) |

업무 흐름: 사고 접수 → 손해사정사 배정 → 심사 → 결재 → 지급 → 대사. 상세 설계는 `docs/설계.md`.

스택: **넥사크로 N v24** · **eGovFrame 4.2 (Spring MVC 5.3, XML 설정)** · MyBatis 3.5 (EgovAbstractMapper, statement ID 문자열) · **Oracle 21c XE** · **Tomcat 9** · Java 17 · JUnit 5 + H2(Oracle 모드)

핵심 차별점: 넥사크로 X-API(상용) 없이 **Dataset XML 통신을 직접 구현** (`cg.cmmn.nexacro`).

---

## 2. 환경 (이 PC 기준, Windows 11)

| 항목 | 위치 / 명령 |
|---|---|
| 프로젝트 (유일한 작업 폴더) | `C:\Users\user\projects\claimgate` |
| GitHub | `https://github.com/jun12010615/claimgate` (public, main) |
| JDK | `C:\Program Files\Zulu\zulu-17` (시스템 기본은 21 → 빌드 시 17 지정) |
| Maven | 시스템 설치 없음 → IntelliJ 번들 사용 |
| Oracle XE | 서비스 `OracleServiceXE` 자동 시작, `localhost:1521/XEPDB1`, 계정 `CLAIMGATE` |
| sqlplus | `C:\app\user\product\21c\dbhomeXE\bin\sqlplus.exe` (`NLS_LANG=AMERICAN_AMERICA.AL32UTF8` 설정 후 사용) |
| Tomcat 9 | `C:\JSP\apache-tomcat-9.0.125` (`bin\setenv.bat`에 JAVA_HOME·CG_DB_PASSWORD, **ASCII만**) |
| Tomcat 10 | `C:\JSP\apache-tomcat-10.1.53` — **사용 불가** (jakarta 네임스페이스) |
| 넥사크로 Studio | Nexacro N SDK 24.0.0, 프로젝트 `client\ClaimGate.xprj` |
| 넥사크로 공식 템플릿 (형식 참고용) | `C:\Users\user\Documents\TOBESOFT\nexacro N\templates\projectTemplate\application\basic\DesktopMDI` |

### 자주 쓰는 명령 (Git Bash)

```bash
# 빌드·테스트
cd /c/Users/user/projects/claimgate/server
export JAVA_HOME="/c/Program Files/Zulu/zulu-17"
MVN="/c/Program Files/JetBrains/IntelliJ IDEA 2023.3.2/plugins/maven/lib/maven3/bin/mvn"
"$MVN" -B test
"$MVN" -B -q package -DskipTests && cp target/cg.war /c/JSP/apache-tomcat-9.0.125/webapps/   # 재배포 (자동 리로드)

# Tomcat 실행 (도구에서 띄울 때: PowerShell, 백그라운드)
#   $env:CATALINA_HOME="C:\JSP\apache-tomcat-9.0.125"; $env:CATALINA_BASE=$env:CATALINA_HOME; & "C:\JSP\apache-tomcat-9.0.125\bin\catalina.bat" run
# 사용자가 직접: bin\startup.bat / shutdown.bat

# 실서버 수동 호출 (넥사크로와 같은 XML)
X='<?xml version="1.0" encoding="UTF-8"?><Root xmlns="http://www.nexacroplatform.com/platform/dataset"><Parameters>'
curl -s -c /tmp/c -H "Content-Type: text/xml" --data-binary "${X}<Parameter id=\"USER_NO\">M0001</Parameter><Parameter id=\"PASSWORD\">1234</Parameter></Parameters></Root>" http://localhost:8080/cg/login/login.do

# DB 재구성 (DROP USER CLAIMGATE CASCADE 후)
#   sqlplus system/<pw>@localhost:1521/XEPDB1 @db/00_create_user.sql <pw>
#   sqlplus claimgate/<pw>@localhost:1521/XEPDB1  →  set define off  →  @db/01_ddl.sql  →  @db/02_seed.sql
```

샘플 계정 (비밀번호 `1234`): `R0001` 접수담당 · `A0001`/`A0002`(T1) `A0003`(T2) 손해사정사 · `M0001`/`M0002`(T1) 심사팀장 · `Z0001` 관리자

---

## 2-1. 처음 실행하는 사람을 위한 매뉴얼 (이 PC 기준)

> 설치는 이미 끝나 있음 (Oracle XE, Tomcat 9, JDK 17, 넥사크로 Studio). 아래 순서대로 켜기만 하면 된다.

### ① DB(Oracle) 켜져 있는지 확인
Oracle은 Windows 서비스라 **PC를 켜면 자동으로 실행**된다. 따로 켤 필요 없음.
- 확인: `Win + R` → `services.msc` → `OracleServiceXE`와 `OracleOraDB21Home1TNSListener`가 **"실행 중"**
- 멈춰 있으면: 각각 우클릭 → **시작** (Listener 먼저, 그다음 ServiceXE)

### ② 서버(Tomcat) 켜기
1. `C:\JSP\apache-tomcat-9.0.125\bin\startup.bat` 더블클릭
2. 검은 창이 뜨고 마지막 줄에 **"서버가 [xxxx] 밀리초 내에 시작되었습니다"**가 나오면 준비 완료 (5초 정도)
3. 확인: 브라우저에서 `http://localhost:8080/` → 고양이 페이지가 뜨면 Tomcat 정상
4. 끌 때: 같은 폴더의 `shutdown.bat` (검은 창을 X로 닫아도 꺼지지만 shutdown.bat 권장)

> ⚠️ `C:\JSP\apache-tomcat-10.1.53`(Tomcat 10)은 이 프로젝트에서 **동작하지 않음**. 둘을 동시에 켜면 8080 포트 충돌.
> DB 비밀번호는 `bin\setenv.bat`의 `CG_DB_PASSWORD`에서 읽는다 (저장소에 없음).

### ③ 서버 코드를 고쳤을 때 (다시 배포)
```bash
cd /c/Users/user/projects/claimgate/server
export JAVA_HOME="/c/Program Files/Zulu/zulu-17"
"/c/Program Files/JetBrains/IntelliJ IDEA 2023.3.2/plugins/maven/lib/maven3/bin/mvn" -B -q package -DskipTests
cp target/cg.war /c/JSP/apache-tomcat-9.0.125/webapps/
```
Tomcat이 켜진 상태면 `cg.war`가 바뀐 걸 감지해 **10초 안에 자동으로 다시 배포**한다 (검은 창에 "배치가 완료되었습니다" 로그).
IntelliJ에서 하려면: 오른쪽 Maven 탭 → `claimgate > Lifecycle > package` 더블클릭 → `server\target\cg.war` 복사.

### ④ 화면(넥사크로) 실행
1. 넥사크로 Studio → `File > Open Project` → `C:\Users\user\projects\claimgate\client\ClaimGate.xprj`
2. 화면 파일을 새로 만들었거나 밖에서 수정했으면 **`Generate > Application`** (전체 생성)
3. 툴바의 **Launch**로 실행 (웹 브라우저가 아니라 **넥사크로 런타임**으로)
4. 로그인: `R0001`(접수담당) / `M0001`(심사팀장) / `A0001`(손해사정사) / `Z0001`(관리자), 비밀번호 `1234`

> ⚠️ 화면을 고친 뒤에는 **떠 있는 런타임 창을 완전히 닫고** 다시 Launch. 창을 둔 채 재로그인만 하면 옛날 화면이 그대로 남아 빈 화면이 될 수 있다.

### ⑤ 잘 안 될 때
| 증상 | 확인 |
|---|---|
| 로그인 시 "서버와 통신하지 못했습니다" | Tomcat이 켜져 있는지(②), `http://localhost:8080/cg/`가 응답하는지 |
| 로그인 시 "서버 오류 (오류번호: xxxx)" | Tomcat 검은 창이나 `C:\JSP\apache-tomcat-9.0.125\logs\catalina.*.log`에서 같은 오류번호 검색. DB 연결 오류면 ①과 `setenv.bat` 비밀번호 확인 |
| 메뉴를 눌러도 빈 화면 | 런타임 창 닫고 Generate → Launch (④ 경고) |
| 세션이 만료되었습니다 | Tomcat을 재시작하면 세션이 사라짐 → 다시 로그인 |
| 계정이 잠겼습니다 | 비밀번호 5회 실패. SQL Developer에서 `UPDATE CM_USER_M SET LOGIN_FAIL_CNT = 0 WHERE USER_NO = '사번'; COMMIT;` |
| AI 팝업에 "AI 인증 정보(API 키)가 없거나…" | `setenv.bat`의 `ANTHROPIC_API_KEY` 확인 → **Tomcat 재시작** (심사는 AI 없이 계속 가능) |
| "오늘 AI 검토 한도(50건)를 모두 사용했습니다" | 다음 날 또는 `globals.properties` `ai.daily.limit` 조정 후 재배포 |

### ⑥ SQL Developer로 DB 보기
**접속 만들기 (처음 한 번)**
1. SQL Developer 실행 → 왼쪽 "접속" 패널의 **녹색 ＋** (새 접속)
2. 입력:

| 항목 | 값 |
|---|---|
| Name | `ClaimGate` |
| 사용자 이름 | `claimgate` |
| 비밀번호 | CLAIMGATE 계정 비밀번호 ("비밀번호 저장" 체크 시 다음부터 생략) |
| 호스트 이름 | `localhost` |
| 포트 | `1521` |
| **서비스 이름** | **`XEPDB1`** ← "SID"가 아니라 **"서비스 이름"** 라디오 버튼 선택 |

3. **테스트** → 왼쪽 아래 "상태: 성공" → **저장** → **접속**

> 💡 `system`으로 만든 접속(예: ClaimGate-SYSTEM)의 "테이블"에는 **SYSTEM 계정의 테이블만** 보인다. 우리 테이블은 CLAIMGATE 계정 소유라 안 보이는 게 정상.
> 꼭 SYSTEM 접속에서 보려면: 트리 맨 아래 **다른 사용자 → CLAIMGATE → 테이블**, 또는 SQL에서 `SELECT * FROM CLAIMGATE.SG_SAGO_M;`. 평소에는 위처럼 **claimgate 계정으로 접속**하는 게 편하다.

**테이블 보기 (마우스로)**
- 왼쪽 `ClaimGate` 접속 → **테이블** 펼치기 → 테이블 더블클릭 → 위쪽 **데이터** 탭에서 행 확인
- **열** 탭: 컬럼 정의 / **제약 조건** 탭: PK·FK·UNIQUE·CHECK (Gate 2의 `UK_JG_JIGEUP_M_IDEM` 같은 제약 확인용)
- 데이터가 바뀌었는데 안 보이면 데이터 탭의 **새로고침(파란 화살표)**

**SQL로 보기 (워크시트)**
- 접속을 연 뒤 생기는 워크시트 창에 SQL 입력 → 커서를 문장에 두고 **`Ctrl + Enter`** (한 문장 실행), 여러 문장은 **`F5`** (스크립트 실행)

```sql
-- 사고 목록 (상태명·의심등급 포함)
SELECT S.SAGO_NO, S.PIBOHEOMJA_NM, C.CD_NM AS 상태, S.UISIM_JEOMSU, S.UISIM_DEUNGGEUP_CD, S.DAMDANG_NO, S.VERSION_NO
  FROM SG_SAGO_M S
  JOIN CM_CODE_C C ON C.GROUP_CD = 'SG010' AND C.COM_CD = S.SANGTAE_CD
 ORDER BY S.SAGO_NO DESC;

-- 사고 한 건의 상태 이력 (누가 언제 무엇을)
SELECT HIST_SEQ, BEFORE_SANGTAE_CD, AFTER_SANGTAE_CD, SAYU, CHURI_ID, TO_CHAR(CHURI_DT, 'YYYY-MM-DD HH24:MI:SS') AS 처리일시
  FROM SS_SANGTAE_H
 WHERE SAGO_NO = 'SG2026120200002'
 ORDER BY HIST_SEQ;

-- Gate 1: 왜 의심인지 (룰별 점수·근거)
SELECT H.SAGO_NO, H.RULE_CD, R.RULE_NM, H.JEOMSU, H.GEUNGEO
  FROM SG_UISIM_H H
  JOIN SG_UISIM_RULE_C R ON R.RULE_CD = H.RULE_CD
 ORDER BY H.SAGO_NO, H.RULE_CD;

-- Gate 1: 룰 임계값 조정 (배포 없이 다음 접수부터 반영)
UPDATE SG_UISIM_RULE_C SET GIJUN_VAL1 = 10 WHERE RULE_CD = 'R01';
COMMIT;

-- 사용자·권한
SELECT USER_NO, USER_NM, GWONHAN_CD, TEAM_CD, LOGIN_FAIL_CNT FROM CM_USER_M ORDER BY USER_NO;
```

> ⚠️ **SQL Developer는 자동 커밋이 꺼져 있다.** UPDATE/INSERT/DELETE 후 반드시 `COMMIT;` (또는 툴바의 커밋 버튼).
> 커밋하지 않으면 ① 앱에서는 바뀐 값이 안 보이고 ② **그 행이 잠겨서 앱의 저장이 멈춘 것처럼 대기**한다. 되돌리려면 `ROLLBACK;`.
> 샘플 데이터를 처음 상태로 되돌리려면 2장 "DB 재구성" 명령 (전부 지우고 다시 적재).

---

## 2-2. 역할별 조작 요약 · 시연 데이터 · SQL 팁

> 자세한 버전은 `README.md` 5~7장 (역할별 사용법 / 10분 따라 하기 / 시연 데이터와 SQL 팁). 아래는 빠르게 보는 요약.

### 역할별 조작 (화면 공통: [조회] → 행 클릭 → 아래 상세에서 작업, 회색 버튼 = 지금 역할·상태로 불가)
| 로그인 | 화면 | 조작 → 결과 |
|---|---|---|
| `R0001` | 사고 접수·배정 | [신규 접수] → `*` 항목 입력 → [저장] → 접수(10) + Gate 1 점수 / 접수 건 수정 → 점수 재계산 / [접수취소] → 99 |
| `M0001` | 사고 접수·배정 | 접수·배정 건 선택 → 담당 사정사 [검색] 팝업(자기 팀, 업무량순, Enter·1건 자동 선택) → [저장] → 배정(20) |
| `A0001` | 심사 등록 | 배정 건 [심사 시작] → 30 → (선택) ✦ AI 심사 보조 → [의견란에 가져가기] → 손해액·자기부담·결과·의견 → [저장] 또는 [결재요청] → 40 |
| `M0001` | 심사 결재 | 결재요청 건 선택 → 승인(지급: 은행·예금주·계좌 / 고위험이면 확인 사유 필수) → 50 + 지급 지시 / 부지급 → 80 / 반려(사유 필수) → 30 |
| `Z0001` | 지급 현황·대사 | ① 은행 전송(01→02, 전송일=오늘) → ② 모의 은행(시연용 결과 적재) → 기준일 선택 ③ 대사 실행 → 일치만 지급완료(60) |

### 시연 데이터 (Oracle)
| 스크립트 | 내용 | 다시 실행하면 |
|---|---|---|
| `02_seed.sql` | 기본 사고 5건: `…0100001` 접수·M / `…0200002` 접수·**H** / `…0300003` 배정(A0001) / `…0400004` 심사중(A0001) / `…0500005` 결재요청(A0002, M0001·M0002가 결재) | (전체 재구성 때만) |
| `04_demo_daesa.sql` | 기준일 **2026-12-10** 지급 5건 + 은행 결과 → 대사 시 6가지 판정 각 1건 | 이 스크립트 데이터만 지우고 **처음 상태로** |
| `05_demo_ai.sql` | `SG2026120900011` 상해·심사중·A0001·**H**, 모순을 숨긴 긴 서술 | 사고 상태와 **AI 검토 결과까지 지움 → 다음 AI 실행은 새 호출 = 과금(약 $0.05)**. 결과만 보여 줄 거면 돌리지 말 것 (저장 결과는 simsa-v1) |
| `11_demo_bigyo.sql` | `SG2026121200033` 상해·심사중·A0001·L(R02만), 같은 증권 과거 2건 + "손목 처음" 진술 모순 | 결과까지 지움 → 다음 AI 실행 과금(약 $0.08). simsa-v2 실제 결과 저장돼 있음 |

- `② 모의 은행`은 "지급요청인데 은행 결과 없는 건" **전부**를 처리 → 12-10의 은행결과누락 건도 채워져서 다시 대사하면 일치로 바뀜 → `04` 재실행으로 복구
- 실행: `sqlplus claimgate/<pw>@localhost:1521/XEPDB1` → `set define off` → `@db/0x_….sql` (SQL Developer면 파일 열고 F5 후 COMMIT). 한글 깨지면 `NLS_LANG=AMERICAN_AMERICA.AL32UTF8`
- 결재·심사 연습 건 개별 복구 SQL은 6장 함정 표의 "Oracle 실서버로 결재/심사 시험 후 샘플 데이터 복구" 행

### 자주 쓰는 확인 SQL
```sql
-- 지급 지시 (사고당 1건인지, 전송일)
SELECT JIGEUP_NO, SAGO_NO, JIGEUP_AMT, JIGEUP_SANGTAE_CD, YOCHEONG_DT, IDEM_KEY FROM JG_JIGEUP_M ORDER BY JIGEUP_NO;
-- 대사 실행 요약 / 상세
SELECT DAESA_DT, CHONG_CNT, ILCHI_CNT, ICHANG_CNT, SILHAENG_CNT, SILHAENG_ID FROM JG_DAESA_M ORDER BY DAESA_DT DESC;
SELECT * FROM JG_DAESA_H WHERE DAESA_DT = '20261210';
-- AI 검토 기록 (결과 01 완료 / 02 실패 / 03 거절, 모델·프롬프트 버전·토큰·ms)
SELECT GEOMTO_NO, SAGO_NO, RSLT_CD, MODEL_ID, PROMPT_VER, IN_TOKEN_CNT, OUT_TOKEN_CNT, SOYO_MS, ORYU_MSG, INS_ID, INS_DT FROM SS_AI_GEOMTO_M ORDER BY GEOMTO_NO DESC;
-- 오늘 실제 AI 호출 수 (한도 ai.daily.limit=50, 캐시 재사용은 행이 안 생김)
SELECT COUNT(*) FROM SS_AI_GEOMTO_M WHERE INS_DT >= TRUNC(SYSDATE);
```

---

## 3. 구조

```
claimgate/
├ CLAUDE.md / CLAUDE.local.md(비공개)
├ README.md, docs/설계.md            업무 흐름, 상태 전이도, ERD, Gate 1·2 설계
├ db/  00_create_user.sql  01_ddl.sql  02_seed.sql   (Oracle과 H2 테스트가 같은 파일 사용)
│      04_demo_daesa.sql  (Oracle 전용 대사 시연 데이터, 다시 실행하면 초기화)
│      05_demo_ai.sql     (Oracle 전용 AI 시연 사고 SG2026120900011, 다시 실행하면 초기화)
│      06_user_admin.sql  (Oracle 마이그레이션: 사용자 관리 컬럼·메뉴. 12/12 이전 DB에 한 번만, 실서버 반영 완료)
│      07_access_log.sql  (Oracle 마이그레이션: 접속기록 컬럼·CM_LOGIN_H·메뉴. 06 다음에 한 번만, 실서버 반영 완료)
│      08_ai_pyeongga.sql (Oracle 마이그레이션: SS_AI_PYEONGGA_M·SS050 코드·AI 품질 현황 메뉴. 07 다음에 한 번만, 실서버 반영 완료)
│      09_cheombu.sql     (Oracle 마이그레이션: SG_CHEOMBU_M·SQ_SG_CHEOMBU·SG040 서류 구분. 08 다음에 한 번만, 실서버 반영 완료)
│      10_ai_bigyo.sql    (Oracle 마이그레이션: SS_AI_GEOMTO_D 과거 비교 3컬럼·SS030 04. 09 다음에 한 번만, 실서버 반영 완료)
│      11_demo_bigyo.sql  (Oracle 전용 유사 사고 비교 시연: 증권 P-IN-2025-000377 사고 3건, 이번 SG2026121200033. 다시 실행하면 초기화)
├ server/  (Maven war → cg.war, context /cg)
│  └ src/main/java/cg/
│     ├ cmmn/nexacro/     NxXmlReader/Writer, NxRequest/NxResponse, NxDataset, NxErrorCode  ← X-API 대체
│     ├ cmmn/exception/   BizException (RuntimeException, ErrorCode -111)
│     ├ cmmn/session/     SessionUser(record), SessionUtil (로그인 시 세션 재발급)
│     ├ cmmn/interceptor/ JeopsokLogInterceptor(개인정보 접속기록, Auth보다 먼저 등록) · AuthInterceptor (세션 -9009 + 계정 버전 + 임시 비밀번호 차단 + URL 화면ID로 메뉴 권한)
│     ├ cmmn/log/         AccessLogContext(요청·응답 데이터를 요청 속성에 보관), JeopsokLogService(접속기록·로그인 이력 INSERT, 직전 로그인)
│     ├ cmmn/login/       로그인(BCrypt, 5회 잠금, 실패 메시지 통일), 메뉴, 본인 비밀번호 변경, PasswordPolicy(정책·임시 비밀번호)
│     ├ cmmn/cm/cm01/     cm01_001_t 사용자 관리 (관리자: 등록·수정·사용중지·잠금 해제·비밀번호 초기화) · cm01_002_t 접속기록 조회
│     ├ cmmn/home/        홈 "내 할 일" /home/selectMyTask.do (역할별 처리 대기 건수 + 이동 화면·조회 조건 SCH_PARAM)
│     ├ cmmn/com/         /com/com/selectComCode.do, /com/com/selectList.do (SQL_ID 화이트리스트: PopMapper만)
│     ├ ins/cmmn/         SagoSangtae(상태 전이 표), InsComDAO(상태 이력·계약·코드), uisim/ (Gate 1 룰 엔진)
│     ├ ins/sg/sg01/      sg01_001_t 사고 접수·배정 (Controller / Service / ServiceImpl / DAO)
│     ├ ins/ss/ss01/      ss01_001_t 심사 등록 · ss01_002_t 심사 결재 (Gate 2)
│     ├ ins/cmmn/jigeup/  JigeupDAO (지급 지시·멱등키 조회)
│     ├ ins/cmmn/cheombu/ 첨부 서류: CheombuController(/{화면ID}/select|save|delete|downloadCheombu.do) · FileStore(yyyyMM/UUID 저장·SHA-256) · FileTypeChecker(확장자+시그니처)
│     ├ ins/cmmn/ai/      AiClient(Router: claude|fake|off), ClaudeAiClient(SDK), FakeAiClient(테스트), AiPrompt(버전), PiiMasker, QuoteVerifier
│     ├ ins/ss/ss01/      … + ss01_001_tAi* (AI 심사 보조: selectAi / requestAi / saveAiPyeongga) · ss01_003_t AI 품질 현황
│     ├ ins/jg/jg01/      jg01_001_t 지급 현황·대사 (DaesaMatcher = DB 없는 순수 판정 로직)
│     ├ ins/jg/bank/      MockEunhaeng (시연용 모의 은행, bank.mock.enabled)
│     └ ins/jg/batch/     JigeupDaesaBatch (@Scheduled: 16:00 전송 / 16:10 모의 은행 / 06:00 전날 대사)
│  └ src/main/resources/  spring/context-*.xml, mybatis/, mapper/{cmmn,ins}/*.xml, log4j2.xml, globals.properties
│  └ src/test/            NxTestSupport(실제 설정 + H2, 테스트마다 DB 재생성) + 시나리오 테스트
└ client/  (넥사크로 Studio 프로젝트)
   ├ _extlib_/cgLib.json + cgLib/{Util,Transaction,Combo,Popup}.js   ← TypeDefinition Module로 등록 (include 불필요)
   ├ frame/  frameLogin / frameTop / frameLeft / frameHome
   ├ ins/sg/sg01/sg01_001_t.xfdl     사고 접수·배정
   ├ ins/ss/ss01/ss01_001_t.xfdl     심사 등록 · ss01_002_t.xfdl 심사 결재
   ├ ins/jg/jg01/jg01_001_t.xfdl     지급 현황·대사
   ├ pop/sajeongsa_p.xfdl            손해사정사 검색 팝업
   ├ ins/ss/ss01/ss01_003_t.xfdl     AI 품질 현황 (관리자)
   ├ pop/aigeomto_p.xfdl             AI 심사 보조 팝업 (심사 등록 ✦ 버튼 / 결재 화면 조회 전용, 항목별 도움됨·틀림 평가)
   ├ pop/pwchg_p.xfdl                비밀번호 변경 팝업 (상단 버튼 / 임시 비밀번호 로그인 시 강제)
   ├ pop/cheombu_p.xfdl              첨부 서류 팝업 (sg01·ss01_001·ss01_002 상세의 [첨부 서류 N건], paramSCREEN으로 URL 결정)
   └ cmmn/cm/cm01/cm01_001_t.xfdl    사용자 관리 (서비스 prefix `cmmn::`) · cm01_002_t.xfdl 접속기록 조회
```

서비스 prefix: `frame::` `ins::`(하위폴더 포함) `pop::` `cmmn::`(공통 업무 화면) `svcurl::`(=`http://localhost:8080/cg/`). 메뉴의 FORM_URL은 `ins::sg/sg01/sg01_001_t.xfdl` 형식.

---

## 4. 규칙 (반드시 지킬 것)

### 명명
- 업무코드: `CM` 공통 · `GY` 계약 · `SG` 사고 · `SS` 심사 · `JG` 지급
- 테이블 `업무코드_이름_유형`(`_M` 마스터, `_C` 코드, `_H` 이력), 컬럼은 **한글 로마자 대문자 스네이크** + `_CD/_NM/_NO/_DT(CHAR 8)/_YN/_AMT`
- 화면 ID `xx00_000_t` / 팝업 `이름_p` → URL `/{화면ID}/{메서드}.do`, 클래스 `{화면ID}Controller/Service/ServiceImpl/DAO`, 매퍼 namespace `{화면ID}Mapper`, 패키지 `cg.ins.{업무}.{메뉴그룹}.web|service|service.impl`
- 서비스 ID 대문자 스네이크(`SELECT_MAIN`), 데이터셋 `dsSch`(1행)/`dsMain`/`dsXxxCbo`, 컴포넌트 접두사+바인딩 컬럼명(`edtSAGO_NO`, `cboSANGTAE_CD`), 이벤트 `{div}_{comp}_{event}`

### 넥사크로 스크립트
- 헤더 주석(화면명/화면설명=메뉴경로/작성자/작성일) + **6개 섹션 고정 순서** (FORM 변수 → FORM EVENT → TRANSACTION → CALLBACK → 사용자 FUNCTION → COMPONENT EVENT)
- 함수 주석 `/* 함수설명 : ... * Parameter : ... */`, `[필수]` 표기
- ES5(`var`, `function`), 탭 들여쓰기, **콤마 선행**, `=`/`:` 세로 정렬, 한글 메시지 리터럴
- 흐름: 버튼 → `gfnUpdateToDatasetAll` → `fnPreXxx`(검증) → `fnXxx` → `fnCallback`(첫 줄 `if (nErrorCode < 0) return;`) → 저장 성공 시 알림 + 재조회
- **이어지는 조회는 콜백에서 호출** (동기 호출 순서로 값이 덮어써지는 버그 방지)
- 속성은 `set_xxx()`, 그리드 이벤트는 `e.row < 0` 체크, 팝업 반환 전 `rowposition` 체크
- Div 안 Combo의 innerdataset은 **`@dsXxx`** (부모 폼 Dataset 참조). 그리드 combodataset은 이름만
- 콜백 호출 규칙: `this.lookupFunc(cb).call(svcId, code, msg)` (넥사크로 래퍼: 첫 인자도 파라미터)
- 사용자 식별값(사번 등)은 서버로 보내지 않음. `PGM_ID`는 gfnTransaction이 현재 메뉴에서 자동 추가

### 서버
- Controller: `NxRequest.receivePlatformData → getVariable()/getDS() → Service → NxResponse.setDataSet(list,"dsResult") → sendPlatformData`, catch에서 `sendException`. 저장·변경은 `method = POST`
- 데이터 변경 서비스 메서드는 **`save*/insert*/update*/delete*`** (이름 규칙 AOP 트랜잭션 + rollback-for). 조회는 read-only
- 저장 처리 순서: **권한 → 현재 상태·버전 확인(DB 기준, OrgRow 불신) → 입력 검증 → 조건부 UPDATE → 반영 건수 != 1 이면 예외 → 상태 이력**
- 사용자 식별·감사 컬럼은 **`#{session.USER_NO}`만** (`NxRequest`가 모든 Map에 session을 주입, 클라이언트 값 덮어씀)
- 상태 변경은 `SagoSangtae.checkTransit()` + `WHERE SANGTAE_CD=기대상태 AND VERSION_NO=조회버전`
- BizException 메시지: 사용자용 문장, `[사고번호] ...` 형식, 권한 없음/대상 없음 구분하지 않음
- 그 외 예외는 `-1` + 오류번호(원문은 서버 로그만). 개인정보는 INFO 로그 금지, 조회 시 연락처 마스킹
- Oracle VARCHAR2는 바이트 기준 → 문자열 길이 검증은 UTF-8 바이트로

### SQL / DB
- 매퍼: `parameterType/resultType="HashMap"`, 콤보는 `COM_CD/CD_NM`, 콤마 선행·키워드 오른쪽 정렬, `<if test='X != null and X != ""'>`, 부등호는 `CDATA`, ORDER BY 명시
- `db/*.sql`은 **Oracle과 H2(Oracle 모드) 모두에서 실행**돼야 함 → PL/SQL 금지(별도 파일), 표준적인 문법만
- **`;` 뒤 같은 줄에 주석 금지** (sqlplus가 주석까지 SQL로 보내 ORA-02158 발생)
- 새 SQL은 H2 테스트 통과 후 **실제 Oracle에서도 한 번 실행**해서 확인

### 테스트
- 통합 테스트는 `NxTestSupport` 상속: 실제 `context-*.xml` + `dispatcher-servlet.xml` + H2, **테스트마다 DB 재생성**, 테스트 메서드에 `@Transactional` 금지 (서비스 롤백을 실제로 검증하기 위함)
- 넥사크로와 같은 XML을 `nxParams()/nxDataset()`으로 만들어 MockMvc로 호출. 로그인은 세션을 재발급하므로 `login()`이 돌려주는 세션을 사용
- 현재 **236개 전부 통과**. 테스트는 `ai.provider=fake`(pom surefire systemProperty) → 실제 AI 호출·비용 없음 (Gate 2 동시성 테스트는 10회 반복 포함)

### Git
- 커밋 메시지 한글, 끝에 `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`
- 커밋 전 비밀번호·회사 자료 포함 여부 확인. Studio 생성물(`$Geninfo$`, `_resource_/$temporary$/`, `_resource_/_theme_/`)은 ignore

---

## 5. 진행 상황

### ✅ 완료
| 영역 | 내용 | 검증 |
|---|---|---|
| 넥사크로 XML 코덱 | 파싱/생성, XXE 차단, 숫자 검증, 행 상태·OrgRow, 제어문자 제거 | 단위 테스트 8 |
| 공통 | 예외→ErrorCode 매핑(오류번호), 세션, AuthInterceptor(세션 + 화면 권한) | 통합 테스트 |
| 로그인 | BCrypt, 세션 재발급, 실패 메시지 통일, 5회 잠금(실패횟수 롤백 안 되게 결과값 반환), 권한별 메뉴 | 통합 6 + Tomcat 실호출 |
| sg01_001_t 서버 | 조회(기간 1년 제한, 마스킹, 등급 필터), 접수/수정/배정·재배정/접수취소(99) 한 트랜잭션, 낙관적 락, 상태 이력, 계약 검증 | 통합 11 |
| Gate 1 룰 엔진 | R01~R03, 임계값 테이블 조정, 100점 상한, 근거 문장, 접수·수정 시 재평가 | 단위 27 + 통합 8 + Oracle 확인 |
| 공통 조회 | 공통코드 일괄, SQL_ID 화이트리스트(PopMapper만, SELECT만), 사정사 검색(팀장=자기 팀, 업무량순) | 통합 8 + Tomcat 실호출 |
| 인프라 | Oracle XE + CLAIMGATE 스키마/시드 적재, Tomcat 9 배포, GitHub 공개 | |
| 넥사크로 공통 | cgLib 모듈(Util/Transaction/Combo/Popup), 공통 콜백(-9009/-111/-1) | |
| 넥사크로 프레임 | 로그인 · 상단 · 좌측 메뉴 트리 · 홈(Gate 소개) | **Studio에서 로그인·메뉴·로그아웃 확인 완료** |
| sg01_001_t 화면 + sajeongsa_p 팝업 | 검색/그리드(의심등급 색·근거 툴팁)/상세 입력/권한별 편집 제어/배정 팝업(Enter+1건 자동 선택) | **런타임에서 조회·신규 접수 저장·배정(팝업) 확인 완료** (2026-12-11) |
| **Gate 2 결재·지급 서버 (ss01_002_t)** | 결재 목록(팀장=자기 팀), 승인(지급 50+지급지시 / 부지급 80), 반려(30, 사유 필수). 멱등키 재요청 시 처음 결과 반환, 사고 행 FOR UPDATE로 결재 직렬화, 금액은 DB 심사 결과, 4-eyes, 고위험 확인 사유 필수, 계좌 검증 | 통합 13 (동시성 2개는 10회 반복) + **Oracle 실서버에서 동시 10요청 × 3회 × 2시나리오 확인** |
| **ss01_001_t 심사 등록 (서버+화면)** | 사정사 자기 배정 건만(관리자 조회만), 심사 시작 20→30, 저장(30 유지·버전 증가), 저장+결재요청 30→40 한 트랜잭션. **지급예정액은 서버 계산**(지급: 손해−자기부담 / 부지급: 0, 화면은 미리보기만), 자기부담≤손해, 보장한도 이하, 요청 시 결과·의견 필수. 최근 반려 사유 표시 | 통합 15 (전체 흐름 20→30→40→팀장 승인→지급액=심사 금액 포함) + Oracle 실호출 + HTML5(cgui)+Chrome + **넥사크로 런타임에서 20→30→40→승인→지급 전체 흐름 확인** (2026-12-11) |
| **AI 심사 보조 (ss01_001_t + aigeomto_p)** | 사정사가 버튼 → 서버가 사고·계약·Gate 1 근거를 모아 **이름·연락처·주민번호·계좌 마스킹** → Claude(구조화 출력: 요약/확인 필요 사항+원문 인용/추가 서류/질문/의견 초안) → **인용을 원문과 대조해 N이면 ⚠ 표시** → `SS_AI_GEOMTO_M/D`에 저장(실패·거절도 기록, 모델·프롬프트 버전·토큰·시간). 같은 입력 해시면 재호출 안 함, 일일 한도 50, **AI 호출 중 DB 커넥션 미점유**(request* AOP 제외 + 저장만 TransactionTemplate). 의견 초안은 "가져가기" 후 사람이 저장해야 반영 | 단위 10 + 통합 14 (트랜잭션 미점유 테스트는 설정을 빼면 실패하는 것까지 확인) + Oracle에서 키 없는 상태 실호출(실패 결과로 기록) + HTML5 화면 + **실제 Claude 호출 확인** (2026-12-11: 22초, 입력 2,814/출력 2,185 토큰 ≈ $0.055, 심어 둔 모순 3개 + 심지 않은 모순 1개(접수일 뒤의 수술) 발견, 인용 5개 모두 원문 확인 Y, 이름 [피보험자]로 전송, 재요청은 캐시 0.1초) |
| **jg01_001_t 지급 현황·대사 + 일일 배치** | ① 은행 전송(01→02, 전송일=대사 기준일) ② 모의 은행(시연용) ③ 대사: 기준일의 지급지시 ↔ 은행 결과 → 일치/금액불일치/은행결과누락/지급지시누락/은행처리실패/은행중복처리. **일치만 지급완료(03)+사고 60 확정**, 실패는 09, 나머지는 상태 그대로. 같은 날짜 재실행 = 같은 결과(`JG_DAESA_M` 행 잠금으로 직렬화, 결과 지우고 다시 씀, 실행 횟수 기록). 부분 확정 금지(이상 데이터면 기준일 전체 롤백). 배치는 같은 서비스를 `BATCH` 사용자로 호출. 실행은 관리자만 | 단위 8 + 통합 20(동시 재실행 10회 반복) + **Oracle 동시 10요청×3회** + HTML5(cgui)+Chrome (관리자 실행·팀장 조회 전용) |
| **사용자 관리·비밀번호 (cm01_001_t + pwchg_p)** (2026-12-12) | 관리자 계정 발급(임시 비밀번호 1회 표시, SecureRandom 12자) → 첫 로그인 변경 강제(**서버 인터셉터가 변경 URL 외 차단**). 수정·사용중지(삭제 없음)·잠금 해제·초기화. 본인 권한 변경/사용중지 금지, 02·03 팀 필수, 진행 중 담당 사고 있으면 권한·팀 변경/사용중지 금지. `CM_USER_M.VERSION_NO`를 세션에 보관 → 인터셉터가 요청마다 비교해 **계정 변경 시 열린 세션 즉시 종료**. 본인 변경은 현재 비밀번호 확인(실패도 5회 잠금에 누적), 변경 시 다른 세션 종료 | 단위 11 + 통합 16 + Oracle 마이그레이션 실행 + HTML5(cgui)+Chrome: 등록→임시 비밀번호 로그인→강제 팝업→약한 비밀번호 거절→변경 / 강제 팝업 닫으면 로그아웃 (시험 계정 T9001은 삭제함) |
| **접속기록·로그인 이력 (cm01_002_t)** (2026-12-12) | 업무 화면 URL마다 `CM_JEOPSOK_LOG_H`: 사번·화면·수행(R/W/A, 메서드명 규칙)·조건(비밀번호 제외, 이름·연락처·SEARCH 마스킹)·정보주체(SAGO_NO·USER_NO 최대 20 + 외 N건)·응답 건수·결과·IP·ms. 권한 차단은 `-403`(기록 전용). 로그인 `CM_LOGIN_H` S/F/L/O(없는 사번도, 로그인 이력 저장 실패 시 로그인 실패). 로그인 응답에 PREV_LOGIN_DT/IP·FAIL_SINCE_CNT → 홈 표시. 조회 화면: 점검 사유(차단·대량 100건↑·07시 전/22시 후·잠김·없는 사번), 92일·1000건, 수정·삭제 기능 없음 | 통합 11 + Oracle 마이그레이션 + HTML5(cgui)+Chrome (홈 '실패 2회' 경고, 접속기록·로그인 이력 화면). 시연 중 남은 Oracle 로그 행은 설계상 지우지 않음 |
| **홈 "내 할 일" (frameHome + cmmn/home)** (2026-12-12) | 역할별 카드(최대 3): 01 배정 전 접수·오늘 접수 / 02 심사 시작(20)·심사 중(30, **반려 건 경고**)·결재 대기(40) / 03 배정 대기(10)·우리 팀 결재 대기(40, **고위험 경고**) / 09 은행 전송 대기·대사 대기(**가장 오래된 전송일을 대사 기준일로**)·최근 대사 이상. 조건은 각 화면 조회 조건과 동일 → 서버가 `SCH_PARAM`("컬럼=값&…")을 내려주고 카드 클릭 시 `frameLeft.fnOpenMenuByPgm` → `gvMenuParam` → 화면 LOAD 콜백의 `gfnApplyMenuParam(dsSch)`가 한 번만 적용(메뉴로 직접 열면 기본 조건). 건수만 반환(접속기록 대상 아님). 상단 **[홈]** 버튼 추가, 임시 비밀번호 상태에선 조회 안 함 | 통합 7 + **Oracle 실호출 4역할** (ORA-00937 발견·수정) + HTML5(cgui)+Chrome: 카드→sg01(접수·미배정·1년, 2건)·ss01_002(40, 1건)·jg01(지급요청·기준일 12-10), 메뉴 직접 열기는 기본 조건 |
| **결재 화면 AI 결과 조회 (ss01_002_t + aigeomto_p 조회 전용)** (2026-12-12) | `/ss01_002_t/selectAi.do`: 권한은 결재 화면 기준(팀장 = 자기 팀 사정사가 심사한 건, `selectSagoSimsa`·`outOfTeam` 재사용, 관리자 전체), 결과는 `ss01_001_tAiService.selectAiResult`(권한 확인 없는 읽기, 호출자가 확인)로 **저장된 것만 읽음 → AI 호출 경로 없음·비용 0**. 결재 목록 `AI_YN`(성공 검토 있음) → 그리드 ✦ 열, "심사 내용" 옆 [✦ AI 검토 결과](없으면 회색 "AI 검토 없음"). 팝업은 `paramSCREEN="ss01_002_t"`면 조회 URL 전환 + 실행·가져가기 숨김 + 결재자용 안내 | 통합 4 (팀장 조회·AI 미호출 / 타 팀·사정사 URL 차단·관리자 / 심사 없음·검토 없음 / 실패만 있으면 AI_YN 없음) + **Oracle 실호출**(M0001 `SG2026121100021` 결과 조회, A0001 -403) + HTML5(cgui)+Chrome 팝업 확인 |
| **AI 항목 평가 + AI 품질 현황 (ss01_003_t)** (2026-12-12) | 팝업 그리드 [도움됨]/[틀림] 열 클릭 → 즉시 저장(다시 누르면 취소), `SS_AI_PYEONGGA_M` (검토번호·항목·사번 PK, UPDATE→0건이면 INSERT→PK 충돌 시 UPDATE). 평가 권한 = 업무 당사자만: 담당 사정사(`/ss01_001_t/saveAiPyeongga.do`), 자기 팀 팀장(`/ss01_002_t/…`), 관리자는 조회만(열 숨김). 항목이 그 사고의 검토인지 DB로 확인, 평가 화면(PGM_ID)은 서버가 정함, 조회 시 MY_PYEONGGA_CD(본인 평가만). 품질 현황(관리자): 프롬프트 버전×모델별 검토·성공·실패율·평균 초·토큰·**환각률(인용 미확인 N / 인용)**·평가 항목·도움됨·틀림·**도움 비율**, 버전 클릭 → 틀림/도움됨 항목 목록(최대 500). 집계는 인라인 뷰 분리(ORA-00937 회피), 기간 최대 366일 | 통합 7 (덮어쓰기·취소·상태 불변·권한·다른 사고 항목 차단·지표 수치 계산 검증) + Oracle 08 마이그레이션·실호출(집계 SQL 포함, 시험 평가는 취소함) + HTML5(cgui)+Chrome: A0001·M0001 평가 클릭, Z0001 품질 화면·라디오 전환 |
| **첨부 서류 (cheombu_p + cg.ins.cmmn.cheombu)** (2026-12-12) | 사고별 서류 업로드(multipart, 지연 파싱)·목록·다운로드·삭제 표시. URL `/{화면ID}/xxxCheombu.do` → 인터셉터가 화면 메뉴 권한 확인 후 서비스가 화면별 규칙: sg01 = 01·03 보기, **01이 10·20에서 올림** / ss01_001 = 담당 사정사 보기, **20·30에서 올림**(관리자 보기) / ss01_002 = 자기 팀 팀장 보기만. 결재요청(40) 이후 누구도 변경 불가, 삭제는 본인 것만(DEL_YN). 검증을 전부 먼저(개수 5·크기 10MB·확장자·**시그니처**·이름 300바이트·SG040) → 사고 행 FOR UPDATE → 사고당 20개 → 저장. DB 롤백 시 `TransactionSynchronization`이 쓴 파일 삭제. 다운로드: 사고번호까지 일치·해시 재검증(변조면 거절), `filename*=UTF-8''`, nosniff, 접속기록 **D**(`download*`), 실패는 HTTP 404/500 + 짧은 문구. 목록 3개에 CHEOMBU_CNT | 통합 8 + Oracle 09 반영·curl 실호출(업로드·시그니처 거절·다운로드 동일 바이트·A0001 -403·접속기록 D) + HTML5(cgui)+Chrome: R0001 팝업 목록·권한·버튼 (파일 선택 창은 자동화 불가 → 런타임 확인 필요). 시험 파일·행은 지움 |
| **AI 유사 사고 비교 (프롬프트 simsa-v2)** (2026-12-13) | `selectPastSago`: 같은 증권·다른 사고·99 제외·**이번 접수일까지 접수**·사고일 최근 5건 → `pastForPrompt`(P1.. id, 그 사고 이름+이번 이름 마스킹, 1,500자) → `<past_claims>` 블록(없으면 "없음") → `AiReview.pastComparisons`(pastId·severity·content·quote·pastQuote, 최대 3) → `SS_AI_GEOMTO_D` GUBUN 04 + `BIGYO_SAGO_NO/BIGYO_INYONG/BIGYO_INYONG_HWAGIN_YN`(그 과거 원문과 대조, 모르는 id면 번호 null·N). 응답 `dsAiPast`(내용·이름 제외, 접속기록 정보주체에 과거 사고번호 포함). 화면 순서 01→04→02→03, 팝업 "이번/과거" 인용 + 과거 사고 한 줄. 품질 현황 환각률에 과거 인용 포함 | 통합 7 (`AiBigyoFlowTest`) + Oracle 10·11 반영 + **실제 Claude 1회** (35초, 4,632/3,109 토큰: 진술 모순 H·경위 반복 M·젖은 바닥 L, 인용 8개 Y, P1/P2→사고번호) + HTML5(cgui)+Chrome 팝업 |
| **ss01_002_t 결재 화면** | 목록·심사 내용·Gate 1 근거·결재 입력, 멱등키(행 선택 시 생성·재시도 시 재사용·성공 시 폐기), 비활성 버튼 회색 | **HTML5(cgui)+Chrome에서 확인** (2026-12-11): 필수 검증 → 승인(지급번호 안내) → 재조회 / "응답 유실 후 재클릭" 재현 시 REPLAY 안내·중복 지급 없음 |

### ⏳ 다음 할 일 (우선순위 순)

> 기능 구현(MVP)은 **전부 끝남**: 접수·배정 → 심사(+AI) → 결재(Gate 2) → 지급·대사(배치). 남은 건 검증·제출 정리·확장.

1. **사용자 최종 테스트** (진행 중일 수 있음) — 순서: 자동 테스트 210 → `04`(·`05`) 초기화 → README "10분 따라 하기" 11단계 → 예외 확인(고위험 사유 없이 승인 / 반려 사유 없음 / 자기부담>손해 / 한도 초과 / 상품≠사고유형 / 타인·타팀 건 안 보임 / 5회 잠금 / 낙관적 락) → `SELECT SAGO_NO, COUNT(*) FROM JG_JIGEUP_M GROUP BY SAGO_NO HAVING COUNT(*) > 1` 0행. **새 세션은 먼저 사용자에게 결과(막힌 단계·메시지)를 물어볼 것**
2. **제출용 정리 (12/17까지)**
   - ✅ README 사용 설명서 (누구를 위한·기능·상태표·실행·역할별 사용법·10분 따라 하기·시연 데이터/SQL 팁·문제 해결·핵심 설계)
   - ⬜ **화면 캡처**: 사용자가 런타임에서 촬영 → `docs/img/` → README에 삽입 (추천 4장: 사고 목록 의심등급 색 / AI 팝업 / 고위험 결재 / 대사 결과)
   - ⬜ 아키텍처 그림 (넥사크로 ↔ Nx XML 코덱 ↔ Controller/Service/DAO ↔ Oracle, 배치, Claude API) · ERD 이미지
   - ⬜ `docs/설계.md`에 AI 심사 보조 섹션 (README 9장 표 내용 기반)
3. **AI 기능 확장** (사용자가 "나중에 AI 기능 좀 추가"하고 싶어함. 원칙 유지: **권고만·마스킹·감사 기록·실패해도 업무 계속·캐시/한도**, 테스트는 FakeAiClient)
   - ✅ 결재 화면(ss01_002_t)에서 팀장이 **AI 검토 결과 조회** (2026-12-12)
   - ✅ **담당자 피드백** + AI 품질 현황 화면 (2026-12-12)
   - **서류 읽기**: 진단서·영수증 PDF/이미지를 Claude에 보내 청구 금액·날짜와 대조 (업로드 기능부터 필요, 개인정보 주의)
   - **유사 사고 비교**: 같은 피보험자·증권의 과거 사고 서술과 비교해 반복 패턴 지적 (Gate 1 R02 보강)
   - **대사 이상 건 설명 초안**: 금액불일치·중복처리 건의 확인 절차 제안 (관리자용)
4. **기본 기능 보완 (보류 — 사용자가 "나중에 이어서" 하기로 함, 2026-12-12)**
   - 12/12에 "원래 프로그램이라면 있어야 할 기본 기능" 목록을 만들고 1·2번까지 끝냄
     - ✅ 1번 사용자 관리 + 비밀번호 변경 + 임시 비밀번호 변경 강제 (`58db48e`)
     - ✅ 2번 개인정보 접속기록 + 로그인 이력 + 접속기록 조회 (`e66cc8a`, 기록 대상 좁히기는 그다음 커밋)
   - ⬜ **3번 이메일 비밀번호 찾기**: 로그인 화면 "비밀번호 찾기" → 사번+이메일 확인 → 1회용 재설정 링크/코드(만료·1회 사용·해시 저장) → 새 비밀번호(PasswordPolicy). 개발은 **가짜 발송기(로그/DB에만 남김)**, 실제 SMTP는 `globals.properties` 설정으로 전환. `CM_USER_M`에 이메일 컬럼 필요(마이그레이션 08). 계정 존재 여부를 응답으로 드러내지 않기, 요청 횟수 제한
   - ✅ 4번 중 **홈 "내 할 일"** (2026-12-12)
   - ✅ 4번 중 **첨부파일** (2026-12-12)
   - ⬜ **4번 나머지**: **엑셀 다운로드**(조회 결과, 마스킹 유지, 접속기록은 첨부와 같은 'D' — `download*` 메서드 이름이면 자동)
   - 사용자가 "3번 가자"/"4번 가자"라고 하면 위 내용으로 바로 시작
5. 제출 후: 엑셀 다운로드(4번에 포함), REST 어댑터(같은 Service 재사용), Linux Apache+Tomcat 배포, HTML5 Generate 후 같은 Tomcat(`/cg/ui/`) 배포, **시연 영상(넥사크로 평가판 ~2027-01-31 만료 전, 1월 중순까지)**

참고 (완료된 것의 세부)
- 멱등키 규칙(결재 화면): 행 선택 시 `"AP-" + SAGO_NO + "-" + 시각 + 난수` 생성 → 실패·무응답 재시도는 같은 키 → 성공 시 폐기
- 고위험(H) 결재 샘플 = `SG2026120900011` (A0001이 결재요청하면 M0001이 확인 사유 입력 필요)
- AI 시연 결과: `SG2026120900011`에 실제 호출 결과가 저장돼 있음 (비용 없이 바로 보임). `05_demo_ai.sql`을 다시 돌리면 지워지고 다음 실행은 과금

---

## 6. 알게 된 함정 (다시 겪지 않도록)

| 증상 | 원인 / 해결 |
|---|---|
| Spring MVC 시작 실패 `JsonbException: yasson not found` | eGov `psl.dataaccess`가 `javax:javaee-api`를 compile로 끌고 옴 → pom에서 exclusion (WAR에 Servlet API 중복도 방지) |
| SLF4J 바인딩 경고 | eGov가 slf4j-api 2.0 알파를 가져옴 → 1.7.36 고정 (로깅은 eGov 표준 log4j2) |
| `@Resource` 무시 (JDK 17) | `javax.annotation-api` 의존성 필요 |
| MyBatis 시작 오류 (alias) | `HashMap` alias는 내장 → 재정의 금지 |
| sqlplus `ORA-02158` | `;` 뒤 같은 줄 주석 |
| eGov 저장소 curl 400 | curl 차단. Maven으로는 정상 |
| Tomcat 10에서 안 뜸 | javax→jakarta. Spring 5/eGov 4.x는 Tomcat 9 |
| 도구에서 catalina.bat 실행 시 `CATALINA_HOME not defined` | Git Bash→cmd 경유 문제. PowerShell에서 CATALINA_HOME 설정 후 전체 경로로 실행 |
| setenv.bat 한글 주석 오류 | cmd가 UTF-8 한글을 명령으로 해석 → ASCII만 |
| MockMvc 로그인 후 세션 사용 불가 | 로그인 시 세션을 새로 발급 → 결과의 새 세션 사용 |
| 롤백 테스트가 항상 통과/실패 | 테스트에 @Transactional이면 서비스 트랜잭션이 합류 → DB 재생성 방식 사용 |
| 넥사크로 공통함수 못 찾음 | include 대신 `_extlib_` 모듈 등록 (TypeDefinition `<Module url="extlib::cgLib.json"/>`) |
| 브라우저(HTML5) 실행 시 통신 실패 | 다른 출처 → CORS/쿠키. 개발은 넥사크로 런타임, HTML5는 같은 Tomcat에 배포 |
| 같은 트랜잭션에서 재조회했는데 옛 값이 나옴 | **MyBatis 1차 캐시**(기본 SESSION). `localCacheScope=STATEMENT`로 변경함. 동시성 로직에서 "잠근 뒤 다시 조회"가 캐시된 값을 받던 버그 |
| 동시성 테스트가 가끔만 실패 | 타이밍 버그 신호 → 무시하지 말 것. `@RepeatedTest(10)`로 반복, 전체 스위트도 여러 번 실행해서 확인 |
| H2와 Oracle의 잠금 대기 동작 차이 | 커밋 전 행에 대한 UPDATE를 H2는 기다리지 않고 0건을 줄 때가 있음 → DB 동작에 기대지 말고 `SELECT … FOR UPDATE`로 명시적 직렬화 |
| Git Bash에서 curl로 한글 파라미터 전송 시 서버 "요청 형식 오류" | 터미널 인코딩이 UTF-8이 아니라 XML이 깨짐 → 수동 호출은 영문 값으로 (서버 문제 아님) |
| Oracle 실서버로 결재 시험 후 샘플 데이터 복구 | `DELETE FROM JG_JIGEUP_M WHERE SAGO_NO='SG2026120500005'; DELETE FROM SS_SANGTAE_H WHERE SAGO_NO='SG2026120500005' AND HIST_SEQ > 4; UPDATE SG_SAGO_M SET SANGTAE_CD='40', VERSION_NO=0 WHERE SAGO_NO='SG2026120500005'; UPDATE SS_SIMSA_M SET GYEOLJAE_ID=NULL, GYEOLJAE_DT=NULL, UISIM_HWAGIN_SAYU=NULL WHERE SAGO_NO='SG2026120500005'; COMMIT;` |
| Oracle 실서버로 심사 시험 후 샘플 데이터 복구 | `DELETE FROM JG_JIGEUP_M WHERE SAGO_NO IN ('SG2026120300003','SG2026120400004'); DELETE FROM SS_SIMSA_M WHERE SAGO_NO IN ('SG2026120300003','SG2026120400004'); DELETE FROM SS_SANGTAE_H WHERE (SAGO_NO='SG2026120300003' AND HIST_SEQ > 2) OR (SAGO_NO='SG2026120400004' AND HIST_SEQ > 3); UPDATE SG_SAGO_M SET SANGTAE_CD='20', VERSION_NO=0 WHERE SAGO_NO='SG2026120300003'; UPDATE SG_SAGO_M SET SANGTAE_CD='30', VERSION_NO=0 WHERE SAGO_NO='SG2026120400004'; COMMIT;` |
| 넥사크로 BIGDECIMAL 컬럼 값이 `{hi, lo}` 객체 | `nexacro.Decimal`. `String()`·`Number()`는 정상 변환됨 (15자리 확인). 서버 인자로 보낼 때 `String(값)` |
| 런타임에서 새 화면이 빈 화면 (서버 호출도 없음) | 예전에 띄운 `nexacro.exe`를 닫지 않고 재로그인만 함 → **런타임 창을 완전히 닫고 Generate 후 다시 Launch**. 새 파일(특히 새 폴더)은 Generate 대상인지 확인 (outputs에 `.xfdl.js`가 있어야 함) |
| **저장 후 재조회해도 옛 목록 (서버 호출 없이 즉시 "성공")** | TypeDefinition의 데이터 Service(`svcurl`)에 `cachelevel`을 안 적으면 **`session`** → 같은 URL 조회 응답을 캐시해서 재사용. **`cachelevel="none"`** 필수 (2026-12-11 수정, 모든 화면 해당). 확인법: 콘솔 `[gfnCallback]` elapse가 수 ms인데 Tomcat access log에 요청이 없음 |
| 버튼을 비활성으로 했는데 활성처럼 보임 | xfdl에서 `background`를 직접 지정하면 disabled 스타일이 안 먹음 → `set_background()`로 같이 바꾸거나 xcss 클래스 사용 |
| HTML5에서 `this.alert/confirm` | 브라우저 대화상자로 뜸 → Claude in Chrome 자동화가 멈춤. 시험 시 페이지에서 `nexacro.Form.prototype.alert/confirm`을 console 로그로 바꿔 끼우고 진행 |
| AOP 트랜잭션이 외부 호출 동안 커넥션을 잡음 | 메서드 이름 규칙의 `*`(SUPPORTS)라도 AOP가 걸리면 메서드 끝까지 커넥션이 스레드에 묶임 → AI 같은 외부 호출 메서드는 `request*`로 짓고 pointcut에서 제외, 저장만 `TransactionTemplate` |
| AI 응답 대기 중 화면이 먼저 끊김 | 넥사크로 통신 기본 대기 30초 → `environment.xml` `httptimeout="120"`, 서버는 `ai.timeout.sec=55` × (1+재시도 1) = 110초로 항상 먼저 끝나게 |
| 대사 시연 데이터 초기화 | `sqlplus claimgate/<pw>@localhost:1521/XEPDB1` → `set define off` → `@db/04_demo_daesa.sql` (SG20261206xxxx·기준일 20261210 데이터만 지우고 다시 넣음). Oracle 스키마 재구성 시에도 01·02 다음에 실행 |
| **H2 테스트는 통과했는데 Oracle에서 `ORA-00937`** | 집계(SUM 등)와 스칼라 서브쿼리를 GROUP BY 없이 한 SELECT에 섞으면 Oracle은 거부, H2는 허용 → 집계는 인라인 뷰로 분리 (`HomeMapper.selectJigeupCnt`). 새 SQL은 반드시 Oracle 실호출로 확인 |
| 서버 응답 변수(`CNT` 등)가 화면에서 안 보임 | 넥사크로는 응답 Parameter를 **폼 변수**에 넣음 → FORM 변수 영역에 `this.CNT = "";` 선언 |
| **팝업이 `FileUpTransfer is not defined`로 안 열림** | FileDialog·FileUpTransfer·FileDownTransfer는 ComComp 모듈에 있어도 **`typedefinition.xml` `<Components>`에 등록**해야 생성 코드가 클래스를 찾음 (2026-12-12 추가함) |
| HTML5 파일 다운로드 실패를 화면이 모름 | FileDownTransfer는 HTML5에서 숨은 iframe에 form POST → 오류 콜백 없음. 볼 수 있는지는 목록 조회에서 먼저 거르고, 다운로드 URL은 다시 확인 후 HTTP 오류 + 짧은 문구 |
| 그리드 셀 `background`/`color`에 `expr:`이 안 먹음 (v24) | 스타일 속성은 expr 미지원 → `displaytype="decoratetext"` + `text="expr:comp.parent.fnXxx(currow)"`로 `<fc v='#색'><b v='true'>` 태그 반환 (예: `sg01_001_t.fnGradeText`). 배경색이 꼭 필요하면 xcss 클래스 + `cssclass="expr:..."` |

### 화면 디버깅 방법 (런타임은 콘솔을 볼 수 없음)
1. Studio Generate 결과(`C:\Users\user\Documents\TOBESOFT\Nexacro N\outputs\ClaimGate`)를 Tomcat `webapps\cgui`로 복사 → `http://localhost:8080/cgui/index.html` (같은 출처라 CORS 없음)
2. Claude in Chrome으로 열고 `javascript_tool`에서 `nexacro.getApplication()`으로 폼·데이터셋 직접 조사, `read_console_messages`로 `[gfnCallback]` trace 확인
3. Tomcat `logs\localhost_access_log.*.txt`로 화면이 실제로 서버를 호출했는지 확인

---

## 7. 마지막 세션 메모 (2026-12-12 오후) ← 여기부터 읽기

### ⚡ 작업 현황 (다음 세션은 이것부터)
- 🧪 **사용자가 할 런타임 테스트는 `docs/테스트_체크리스트.md`에 모음** (사용자 요청 12/12: 기능을 끝낼 때마다 같은 커밋에서 이어서 적기. 테스트했는지 먼저 묻지 말고 개발 계속)
- 사용자 최종 테스트: **막힌 곳 없이 통과** (사용자 확인, 12/12)
- 사용자가 고른 순서: **기본 기능 → AI 확장 하나** → (남는 시간) 제출용 문서
  1. ✅ 홈 "내 할 일" — `d9bb08c` 커밋·푸시 완료. 자동 테스트 210 통과, Oracle 실호출 4역할, HTML5(cgui)+Chrome 클릭 확인까지 Claude가 끝냄
     - ⬜ **사용자의 넥사크로 런타임 확인은 아직 안 함** → 새 세션은 먼저 "런타임에서 홈 카드 봤어?"라고 물어볼 것
     - 확인 방법: 떠 있는 런타임 창 완전히 닫기 → Studio `Generate > Application` → Launch → `M0001`(배정 대기·결재 대기 카드), `A0001`(카드 3장), `Z0001`(대사 대기 카드 → 기준일 2026-12-10으로 열림), 상단 [홈] 버튼, 메뉴로 직접 열면 기본 조건인지
  2. ✅ **AI 확장 = 결재 화면에서 팀장이 AI 검토 결과 보기** — 테스트 214 통과, Oracle 실호출, HTML5+Chrome 확인 (5장 완료 표)
     - ⬜ 사용자의 넥사크로 런타임 확인: Generate → Launch → `M0001` 심사 결재 → 상태 "지급대기" 조회 → `SG2026121100021`(✦) 선택 → [✦ AI 검토 결과]
  3. ✅ **AI 항목 평가(도움됨/틀림) + 관리자 AI 품질 현황(ss01_003_t)** — 테스트 221, Oracle 08 반영·실호출, HTML5+Chrome 확인
     - ⬜ 런타임 확인: Generate → Launch → `A0001` 심사 등록 `SG2026120900011` ✦ → 항목 평가 클릭 / `Z0001` 심사관리 > AI 품질 현황 (메뉴는 DB에서 오므로 재로그인)
     - 사용자는 "테스트는 나중에 몰아서" 하기로 함 (12/12) → 위 런타임 확인들은 그때 한 번에
     - 다음 AI 후보(5장 3번): 유사 사고 비교, 대사 이상 건 설명 초안, 서류 읽기. 원칙: 권고만·마스킹·감사 기록·실패해도 업무 계속, 테스트는 FakeAiClient
  4. ✅ **첨부 서류** (사용자: "기본기능 이후 유사사고비교 가자") — 테스트 229, Oracle 09 반영, curl·HTML5 확인
     - ⬜ 런타임 확인: Generate → Launch → `R0001` 사고 접수 → 접수 건 선택 → [첨부 서류 0건] → 파일 올리기·더블클릭 내려받기·삭제 / `A0001` 심사 등록 / `M0001` 결재 화면(보기만) / `Z0001` 접속기록 '다운로드'
  5. ✅ **AI 유사 사고 비교** (12/13) — 테스트 236, Oracle 10·11 반영, 실제 Claude 1회 확인. 런타임 확인은 `docs/테스트_체크리스트.md` 5장
     - 다음 후보: 엑셀 다운로드(보완 4번 마지막) / 대사 이상 건 설명 초안(AI) / 제출용 문서
  6. ⬜ 제출용 정리 (12/17까지): 아키텍처 그림·ERD·`docs/설계.md` AI 섹션, 화면 캡처 4장은 사용자가 촬영
- 보류: 보완 3번(이메일 비밀번호 찾기 — 사내 시스템이라 관리자 초기화로 충분, 우선순위 낮다고 사용자에게 말함), 4번 나머지(첨부파일 → 엑셀)
- Tomcat: 이 세션에서 Claude가 띄운 것 → 세션 끝나면 꺼짐. 다음엔 `startup.bat`. `webapps\cg.war`·`webapps\cgui` 모두 최신(홈 카드 반영)


### 12/12 세션에서 한 일
- `58db48e` 사용자 관리 + 비밀번호 변경 + 임시 비밀번호 변경 강제 (`db/06_user_admin.sql` Oracle 반영)
- `fa3ebb2` 사용자 관리 안내 문구가 신규 등록 버튼과 겹치던 것 수정
- `e66cc8a` 개인정보 접속기록 + 로그인 이력 + 접속기록 조회 (`db/07_access_log.sql` Oracle 반영)
- 그다음 커밋: 접속기록 **기록 대상 좁히기** (사용자 지적: "조회할 때마다 건수가 계속 늘어남")
  - 원인: 화면을 열 때마다 콤보·조회가 전부 기록되고, 접속기록 조회 화면 자신도 기록돼서 볼 때마다 목록이 늘어남
  - 해결: `JeopsokLogInterceptor.shouldLog` — 변경·AI·차단·오류는 항상, 조회는 정보주체가 있거나 개인정보로 검색했을 때만, `select*Cbo`는 제외. 접속기록 조회 화면은 항상 기록하되 화면의 **"이 화면 기록 제외"(기본 체크)**로 목록에서만 뺌
- 보완 3·4번은 **보류** (5장 "다음 할 일" 4번에 상세)
- 오후: `d9bb08c` 홈 "내 할 일" (위 "작업 현황" 참고)
- 저녁: 결재 화면 AI 검토 결과 조회 (`/ss01_002_t/selectAi.do`, 팝업 조회 전용 모드)
- 저녁: AI 항목 평가 + AI 품질 현황 (`db/08_ai_pyeongga.sql` Oracle 반영)

## 7-1. 이전 세션 메모 (2026-12-11 밤)

### 이 세션에서 한 일 (커밋 순)
- `e778fe8` jg01_001_t 지급 현황·대사 + 일일 대사 배치 (사용자 런타임 확인 완료)
- `0caeace` AI 심사 보조 (ss01_001_t ✦ 버튼 + `aigeomto_p` 팝업, `cg.ins.cmmn.ai`, `SS_AI_GEOMTO_M/D`) → `fb80668` 실제 Claude 호출 확인
  - 실측: 22초, 입력 2,814 / 출력 2,185 토큰 ≈ $0.055. 심어 둔 모순 2개 + 심지 않은 모순(접수일 뒤 수술) 발견, 인용 5개 모두 원문 확인 Y, 재요청 캐시 0.1초
- `8f885fc` README를 사용 설명서로 전면 개편 + 이 파일 2-2장(역할별 조작·시연 데이터·SQL) + `docs/설계.md` 화면 목록

### 지금 상태 (새 세션 시작 시 확인할 것)
- git: main, 작업 트리 깨끗, 원격과 같음 (이 메모 커밋 포함)
- 테스트: **210개 전부 통과** (`ai.provider=fake`)
- **Tomcat**: 이 세션에서 Claude가 백그라운드로 띄운 것 → **세션 종료와 함께 꺼짐**. 새 세션/사용자는 `C:\JSP\apache-tomcat-9.0.125\bin\startup.bat`로 다시 켤 것 (8080이 이미 잡혀 있으면 기존 것 확인 후)
- `setenv.bat`: `JAVA_HOME`, `CG_DB_PASSWORD`, **`ANTHROPIC_API_KEY`(사용자가 직접 넣음)** — 값은 절대 출력·커밋하지 않기. 키 형식만 확인하려면 값을 찍지 말고 접두사·길이만
- Oracle: 01·02·04·05 + AI DDL 모두 반영됨. 사용자가 최종 테스트 중이라 사고 상태는 바뀌었을 수 있음 → 2장 SQL로 조회해서 판단, 되돌리기는 2-2장 표
- 배포물: `webapps\cg.war`(최신), `webapps\cgui`(HTML5 생성물, 최신 xfdl 반영)
- AI 설정: `globals.properties` `ai.provider=claude`, `ai.model=claude-opus-5-5`, `ai.effort=medium`, `ai.timeout.sec=55`, `ai.daily.limit=50`

### 도구 메모
- 비밀번호 읽기 (값 출력 금지): `PW=$(grep -i "CG_DB_PASSWORD" /c/JSP/apache-tomcat-9.0.125/bin/setenv.bat | sed -E 's/.*CG_DB_PASSWORD=//; s/"//g; s/\r//')`
- sqlplus 스크립트 실행: `NLS_LANG=AMERICAN_AMERICA.AL32UTF8` 후 `printf "set define off\n@db/05_demo_ai.sql\nexit\n" | sqlplus -S "claimgate/${PW}@localhost:1521/XEPDB1"`
- Python으로 한글 출력할 때 `PYTHONIOENCODING=utf-8` (안 하면 콘솔에서 깨져 보임, 데이터는 정상)
- CLI Generate (Studio 없이, 브라우저 검증용) — **PowerShell에서 실행**:
  ```powershell
  $sdk="C:\Program Files (x86)\TOBESOFT\Nexacro N\SDK\24.0.0"
  & "C:\Program Files\TOBESOFT\Nexacro N\Tools\nexacrodeploy.exe" -P "C:\Users\user\projects\claimgate\client\ClaimGate.xprj" -O <출력폴더> -B "$sdk\nexacrolib" -GENERATERULE "$sdk\generate" -REGENERATE
  ```
  → 출력 폴더를 Tomcat `webapps\cgui`로 통째 복사 → `http://localhost:8080/cgui/index.html` → Claude in Chrome으로 검증 (alert/confirm은 console 로그로 바꿔 끼우기, 6장 참고)
- IntelliJ: `server/pom.xml`을 Open as Project, SDK 17. IntelliJ 자체 실행기로 테스트하면 `-Dai.provider=fake` 필요 (Maven 탭 `test`는 pom 설정 적용)

### 다음 세션 시작 멘트 예시
"CLAUDE.md 읽고 이어가자" → **7장 맨 위 "작업 현황"**부터: 런타임 확인 결과를 묻고 → AI 결재 화면 조회 작업 시작.
