# ClaimGate — 보험금이 나가기 전, 두 개의 관문

> **잘못 나가는 돈**(사기·과다 청구)과 **두 번 나가는 돈**(중복 지급)을 막는 사고보험금 심사·지급 백오피스

| 관문 | 막는 것 | 방법 |
|---|---|---|
| **Gate 1** 의심 청구 | 잘못 나가는 돈 | 사기 의심 룰 엔진(점수 + 근거) → 고위험 건은 결재 시 확인 사유 필수 |
| **Gate 2** 정확히 한 번 | 두 번 나가는 돈 | 멱등키 + DB 유니크 제약 + 상태 조건부 UPDATE + 일일 대사 |

손해사정 업무(사고 접수 → 손해사정사 배정 → 심사 → 결재 → 지급 → 대사)를
**넥사크로 N + 전자정부 표준프레임워크 4.2(Spring MVC) + MyBatis + Oracle**로 구현한 개인 프로젝트.

> 🚧 진행 중 — 완료: 넥사크로 XML 코덱, 로그인·권한, 사고 접수·배정(sg01_001_t) 서버, **Gate 1 룰 엔진**, 사고 접수·배정 화면, **Gate 2 결재·지급 서버** / 다음: 결재 화면, 심사 등록, 대사 배치

## 핵심 설계

| 주제 | 어떻게 | 어디 |
|---|---|---|
| 넥사크로 통신 직접 구현 | 상용 X-API 없이 Dataset XML을 StAX로 파싱/생성. XXE 차단, 숫자 검증, 제어문자 제거 | `server/.../cmmn/nexacro` |
| 상태 전이 보장 | 허용 전이 표(`SagoSangtae`) + `UPDATE … WHERE SANGTAE_CD=기대상태 AND VERSION_NO=조회버전` + 반영 건수 확인 | `sg01_001_tMapper.xml` |
| 동시 수정 충돌 | 낙관적 락(`VERSION_NO`). 늦게 저장한 사람은 "다시 조회" 안내 | `Sg01001tFlowTest.optimisticLock` |
| 부분 커밋 방지 | 이름 규칙(`save*`) 트랜잭션 AOP + `rollback-for`. 한 행 실패 시 전체 롤백을 테스트로 검증 | `context-transaction.xml` |
| 서버 권한 검증 | URL의 화면 ID로 메뉴 권한 확인(인터셉터) + 행 단위 역할·팀 검증. 사용자 식별은 세션만 | `AuthInterceptor` |
| 감사 추적 | 모든 상태 전이를 `SS_SANGTAE_H`에 기록, 접수취소는 물리 삭제 대신 상태(99) | `InsComMapper.xml` |
| 개인정보 | 연락처 마스킹 조회, 로그인 실패 메시지 통일, 에러 원문 대신 오류번호 | `NxResponse` |
| **Gate 1 룰 엔진** | 룰 = `UisimRule` 구현체, 임계값·점수 = `SG_UISIM_RULE_C`(배포 없이 조정). 점수·등급·근거 문장 저장, 접수 내용 수정 시 재평가 | `cg.ins.cmmn.uisim` |
| 계약 검증 | 접수 시 증권 존재, 상품=사고유형, 보장기간 내 사고 | `sg01_001_tServiceImpl` |
| **Gate 2 중복 지급 방지** | 멱등키(재요청 시 처음 결과 반환) + 사고 행 FOR UPDATE 직렬화 + 상태 조건부 UPDATE + UNIQUE(SAGO_NO, IDEM_KEY). 동시 10요청 테스트를 H2·Oracle 모두에서 검증 | `ss01_002_tServiceImpl`, `Gate2JigeupFlowTest` |

자세한 내용: [docs/설계.md](docs/설계.md) (업무 흐름, 상태 전이도, ERD, 명명 규칙)

## 실행

```bash
# 1) 테스트 (H2 Oracle 모드, 운영과 같은 db/*.sql 사용)
cd server
mvn test

# 2) DB (Oracle 21c XE, 서비스 XEPDB1)
sqlplus system@localhost:1521/XEPDB1 @db/00_create_user.sql <비밀번호>
sqlplus claimgate@localhost:1521/XEPDB1 @db/01_ddl.sql
sqlplus claimgate@localhost:1521/XEPDB1 @db/02_seed.sql

# 3) 서버 (Tomcat 9 — javax.servlet 기반이라 Tomcat 10 이상은 불가)
mvn package -DskipTests          # → target/cg.war
#    cg.war를 Tomcat 9 webapps/에 복사
#    bin/setenv.bat 에 JAVA_HOME(17)과 CG_DB_PASSWORD 설정 (저장소에 넣지 않음)
#    bin/startup.bat → http://localhost:8080/cg/

# 4) 화면: 넥사크로 Studio에서 client/ClaimGate.xprj 열기 → Launch
```

샘플 계정 (비밀번호 `1234`): `R0001` 접수담당 / `A0001` 손해사정사 / `M0001` 심사팀장 / `Z0001` 관리자

## 기술 스택

Java 17 · eGovFrame 4.2 (Spring 5.3) · MyBatis 3.5 · Oracle 21c XE · Tomcat 9 · 넥사크로 N · JUnit 5 · H2
