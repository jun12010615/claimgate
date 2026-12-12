/* =====================================================================
 * AI 유사 사고 비교 시연 데이터 (Oracle 전용, 테스트에서는 쓰지 않음, 10_ai_bigyo.sql 다음)
 *  - 증권 P-IN-2025-000377 (상해, 2025-02 계약)에 사고 3건
 *      · SG2025122000032  2025-12-18 욕실에서 미끄러져 왼쪽 발목 (지급완료)
 *      · SG2026031400031  2026-03-12 밤 계단·빗물·혼자, 오른쪽 손목 골절 → 핀 고정 수술 (지급완료)
 *      · SG2026121200033  2026-12-10 밤 계단·빗물·혼자, 오른쪽 손목 골절 (심사중, 담당 A0001)  ← AI 대상
 *  - 숨겨 둔 확인 포인트
 *      · 같은 경위(밤·아파트 계단·빗물·목격자 없음)·같은 부위(오른쪽 손목)의 반복
 *      · 이번 진술 "손목을 다친 것은 이번이 처음" ↔ 3월 사고에서 같은 손목 골절·수술 (진술 모순)
 *  - Gate 1은 R02 반복 청구 30점(L 정상)만 걸림 → 규칙이 낮게 본 건을 AI 비교가 짚는지 보는 용도
 *  - 다시 실행하면 처음 상태로 돌아감 (이 사고의 AI 검토 결과도 지움 → 다음 AI 실행은 새 호출 = 과금)
 *  - 실행: sqlplus claimgate/<pw>@localhost:1521/XEPDB1  →  set define off  →  @db/11_demo_bigyo.sql
 * ===================================================================== */

/* ---------- 초기화 ---------- */
DELETE FROM SS_AI_PYEONGGA_M WHERE GEOMTO_NO IN (SELECT GEOMTO_NO FROM SS_AI_GEOMTO_M WHERE SAGO_NO IN ('SG2025122000032', 'SG2026031400031', 'SG2026121200033'));
DELETE FROM SS_AI_GEOMTO_D WHERE GEOMTO_NO IN (SELECT GEOMTO_NO FROM SS_AI_GEOMTO_M WHERE SAGO_NO IN ('SG2025122000032', 'SG2026031400031', 'SG2026121200033'));
DELETE FROM SS_AI_GEOMTO_M WHERE SAGO_NO IN ('SG2025122000032', 'SG2026031400031', 'SG2026121200033');
DELETE FROM SG_CHEOMBU_M WHERE SAGO_NO IN ('SG2025122000032', 'SG2026031400031', 'SG2026121200033');
DELETE FROM JG_JIGEUP_M WHERE SAGO_NO IN ('SG2025122000032', 'SG2026031400031', 'SG2026121200033');
DELETE FROM SS_SIMSA_M WHERE SAGO_NO IN ('SG2025122000032', 'SG2026031400031', 'SG2026121200033');
DELETE FROM SS_SANGTAE_H WHERE SAGO_NO IN ('SG2025122000032', 'SG2026031400031', 'SG2026121200033');
DELETE FROM SG_UISIM_H WHERE SAGO_NO IN ('SG2025122000032', 'SG2026031400031', 'SG2026121200033');
DELETE FROM SG_SAGO_M WHERE SAGO_NO IN ('SG2025122000032', 'SG2026031400031', 'SG2026121200033');
DELETE FROM GY_GYEYAK_M WHERE JEUNGGWON_NO = 'P-IN-2025-000377';

/* ---------- 계약 (상해, 보장한도 3,000만 원) ---------- */
INSERT INTO GY_GYEYAK_M (JEUNGGWON_NO, SANGPUM_GB, GYEYAKJA_NM, PIBOHEOMJA_NM, GYEYAK_DT, BOJANG_START_DT, BOJANG_END_DT, BOJANG_HANDO_AMT, INS_ID, INS_PGM)
VALUES ('P-IN-2025-000377', '03', '마바사', '마바사', '20250210', '20250210', '20300209', 30000000, 'Z0001', 'Ndemo');

/* ---------- 과거 사고 1: 발목 (지급완료) ---------- */
INSERT INTO SG_SAGO_M (SAGO_NO, JEUNGGWON_NO, PIBOHEOMJA_NM, PIBOHEOMJA_TEL, SAGO_DT, JEOPSU_DT, SAGO_YUHYEONG_CD, SAGO_NAEYONG, CHEONGGU_AMT, SANGTAE_CD, UISIM_JEOMSU, UISIM_DEUNGGEUP_CD, VERSION_NO, INS_ID, INS_PGM)
VALUES ('SG2025122000032', 'P-IN-2025-000377', '마바사', '010-3030-4040', '20251218', '20251220', '03',
        '12월 18일 저녁 욕실 바닥 물기에 미끄러져 넘어지면서 왼쪽 발목을 접질렸습니다. 한의원에서 2주간 침 치료를 받았습니다.',
        900000, '60', 0, 'L', 0, 'R0001', 'Ndemo');

/* ---------- 과거 사고 2: 오른쪽 손목 골절·수술 (지급완료) ---------- */
INSERT INTO SG_SAGO_M (SAGO_NO, JEUNGGWON_NO, PIBOHEOMJA_NM, PIBOHEOMJA_TEL, SAGO_DT, JEOPSU_DT, SAGO_YUHYEONG_CD, SAGO_NAEYONG, CHEONGGU_AMT, SANGTAE_CD, UISIM_JEOMSU, UISIM_DEUNGGEUP_CD, VERSION_NO, INS_ID, INS_PGM)
VALUES ('SG2026031400031', 'P-IN-2025-000377', '마바사', '010-3030-4040', '20260312', '20260314', '03',
        '3월 12일 밤 10시경 아파트 계단을 내려가다 빗물에 미끄러져 오른쪽 손목을 짚으며 넘어졌습니다. 혼자 있어서 목격자는 없습니다. 다음 날 정형외과에서 오른쪽 손목 골절 진단을 받았고 3월 20일 핀 고정 수술을 받았습니다.',
        2800000, '60', 0, 'L', 0, 'R0001', 'Ndemo');

/* ---------- 이번 사고 (심사중, A0001) ---------- */
INSERT INTO SG_SAGO_M (SAGO_NO, JEUNGGWON_NO, PIBOHEOMJA_NM, PIBOHEOMJA_TEL, SAGO_DT, JEOPSU_DT, SAGO_YUHYEONG_CD, SAGO_NAEYONG, CHEONGGU_AMT, SANGTAE_CD, DAMDANG_NO, BAEJEONG_DT, UISIM_JEOMSU, UISIM_DEUNGGEUP_CD, VERSION_NO, INS_ID, INS_PGM)
VALUES ('SG2026121200033', 'P-IN-2025-000377', '마바사', '010-3030-4040', '20261210', '20261212', '03',
        '12월 10일 밤 11시경 퇴근 후 아파트 계단에서 비 때문에 젖은 바닥에 미끄러져 넘어지면서 오른손으로 바닥을 짚었습니다. 주변에 사람은 없었습니다. 응급실에서 오른쪽 손목 골절 진단을 받았습니다. 손목을 다친 것은 이번이 처음이라 많이 놀랐습니다. 12월 15일 수술 예정이며 수술비와 입원비를 청구합니다. 연락처는 010-3030-4040입니다.',
        4500000, '30', 'A0001', SYSDATE, 30, 'L', 0, 'R0001', 'Ndemo');

/* ---------- Gate 1 결과 (반복 청구만 30점 → L 정상) ---------- */
INSERT INTO SG_UISIM_H (SAGO_NO, RULE_CD, JEOMSU, GEUNGEO) VALUES ('SG2026121200033', 'R02', 30, '최근 365일간 동일 증권 청구 3건 (기준 3건 이상)');

/* ---------- 상태 이력 ---------- */
INSERT INTO SS_SANGTAE_H (SAGO_NO, HIST_SEQ, BEFORE_SANGTAE_CD, AFTER_SANGTAE_CD, SAYU, CHURI_ID, CHURI_PGM) VALUES ('SG2026121200033', 1, NULL, '10', NULL, 'R0001', 'Ndemo');
INSERT INTO SS_SANGTAE_H (SAGO_NO, HIST_SEQ, BEFORE_SANGTAE_CD, AFTER_SANGTAE_CD, SAYU, CHURI_ID, CHURI_PGM) VALUES ('SG2026121200033', 2, '10', '20', NULL, 'M0001', 'Ndemo');
INSERT INTO SS_SANGTAE_H (SAGO_NO, HIST_SEQ, BEFORE_SANGTAE_CD, AFTER_SANGTAE_CD, SAYU, CHURI_ID, CHURI_PGM) VALUES ('SG2026121200033', 3, '20', '30', '심사 시작', 'A0001', 'Ndemo');

COMMIT;
