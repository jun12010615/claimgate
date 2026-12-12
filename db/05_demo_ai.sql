/* =====================================================================
 * AI 심사 보조 시연 데이터 (Oracle 전용, 테스트에서는 쓰지 않음)
 *  - 사고 내용이 긴 상해 사고 1건: SG2026120900011 (심사중 30, 담당 A0001)
 *  - 서술 안에 일부러 넣어 둔 확인 포인트 (AI가 찾는지 보는 용도)
 *      · 밤 11시 20분 사고인데 "같은 날 오후 9시" 병원 방문 (시간 순서 모순)
 *      · "빗물에 미끄러져" ↔ "맑은 날씨, 청소 후 물기" (원인 서술 불일치)
 *      · 목격자 없음, 계약 13일 만의 사고, 보장한도의 85% 청구 (Gate 1 고위험)
 *  - 개인정보(이름·연락처)가 들어 있어서 마스킹도 같이 확인 가능
 *  - 다시 실행하면 처음 상태로 돌아감 (AI 검토 결과도 지움)
 *  - 실행: sqlplus claimgate/<pw>@localhost:1521/XEPDB1  →  set define off  →  @db/05_demo_ai.sql
 * ===================================================================== */

/* ---------- 초기화 ---------- */
DELETE FROM SS_AI_PYEONGGA_M WHERE GEOMTO_NO IN (SELECT GEOMTO_NO FROM SS_AI_GEOMTO_M WHERE SAGO_NO = 'SG2026120900011');
DELETE FROM SS_AI_GEOMTO_D WHERE GEOMTO_NO IN (SELECT GEOMTO_NO FROM SS_AI_GEOMTO_M WHERE SAGO_NO = 'SG2026120900011');
DELETE FROM SS_AI_GEOMTO_M WHERE SAGO_NO = 'SG2026120900011';
DELETE FROM JG_JIGEUP_M WHERE SAGO_NO = 'SG2026120900011';
DELETE FROM SS_SIMSA_M WHERE SAGO_NO = 'SG2026120900011';
DELETE FROM SS_SANGTAE_H WHERE SAGO_NO = 'SG2026120900011';
DELETE FROM SG_UISIM_H WHERE SAGO_NO = 'SG2026120900011';
DELETE FROM SG_SAGO_M WHERE SAGO_NO = 'SG2026120900011';
DELETE FROM GY_GYEYAK_M WHERE JEUNGGWON_NO = 'P-IN-2026-000911';

/* ---------- 계약 (사고 13일 전 가입, 보장한도 800만 원) ---------- */
INSERT INTO GY_GYEYAK_M (JEUNGGWON_NO, SANGPUM_GB, GYEYAKJA_NM, PIBOHEOMJA_NM, GYEYAK_DT, BOJANG_START_DT, BOJANG_END_DT, BOJANG_HANDO_AMT, INS_ID, INS_PGM)
VALUES ('P-IN-2026-000911', '03', '나라마', '나라마', '20261125', '20261125', '20271124', 8000000, 'Z0001', 'Ndemo');

/* ---------- 사고 (심사중, A0001) ---------- */
INSERT INTO SG_SAGO_M (SAGO_NO, JEUNGGWON_NO, PIBOHEOMJA_NM, PIBOHEOMJA_TEL, SAGO_DT, JEOPSU_DT, SAGO_YUHYEONG_CD, SAGO_NAEYONG, CHEONGGU_AMT, SANGTAE_CD, DAMDANG_NO, BAEJEONG_DT, UISIM_JEOMSU, UISIM_DEUNGGEUP_CD, VERSION_NO, INS_ID, INS_PGM)
VALUES ('SG2026120900011', 'P-IN-2026-000911', '나라마', '010-2345-6789', '20261208', '20261209', '03',
        '2026년 12월 8일 밤 11시 20분경 퇴근 후 귀가하던 중, 거주하는 아파트 단지 내 계단에서 빗물에 미끄러져 넘어지면서 오른쪽 손목을 바닥에 짚었습니다. 당시 혼자였고 목격자는 없습니다. 통증이 심해 같은 날 오후 9시경 집 근처 정형외과에 가서 X-ray 검사 후 손목 골절 진단을 받고 반깁스를 했습니다. 12월 10일 대학병원으로 옮겨 핀 고정 수술을 받았고 현재 입원 중입니다. 사고 당일은 맑았지만 계단 청소 후 물기가 남아 있었던 것 같습니다. 나라마 본인 명의로 수술비, 입원비, 앞으로의 물리치료비까지 포함해 청구합니다. 연락은 010-2345-6789로 부탁드립니다.',
        6800000, '30', 'A0001', SYSDATE, 70, 'H', 0, 'R0001', 'Ndemo');

/* ---------- Gate 1 결과 (계약 직후 40 + 고액 30 = 70 고위험) ---------- */
INSERT INTO SG_UISIM_H (SAGO_NO, RULE_CD, JEOMSU, GEUNGEO) VALUES ('SG2026120900011', 'R01', 40, '계약 후 13일 만에 발생한 사고 (기준 30일 이내)');
INSERT INTO SG_UISIM_H (SAGO_NO, RULE_CD, JEOMSU, GEUNGEO) VALUES ('SG2026120900011', 'R03', 30, '보장한도 8,000,000원 중 6,800,000원(85%) 청구 (기준 80% 이상)');

/* ---------- 상태 이력 (접수 → 배정 → 심사중) ---------- */
INSERT INTO SS_SANGTAE_H (SAGO_NO, HIST_SEQ, BEFORE_SANGTAE_CD, AFTER_SANGTAE_CD, SAYU, CHURI_ID, CHURI_PGM) VALUES ('SG2026120900011', 1, NULL, '10', NULL, 'R0001', 'Ndemo');
INSERT INTO SS_SANGTAE_H (SAGO_NO, HIST_SEQ, BEFORE_SANGTAE_CD, AFTER_SANGTAE_CD, SAYU, CHURI_ID, CHURI_PGM) VALUES ('SG2026120900011', 2, '10', '20', NULL, 'M0001', 'Ndemo');
INSERT INTO SS_SANGTAE_H (SAGO_NO, HIST_SEQ, BEFORE_SANGTAE_CD, AFTER_SANGTAE_CD, SAYU, CHURI_ID, CHURI_PGM) VALUES ('SG2026120900011', 3, '20', '30', '심사 시작', 'A0001', 'Ndemo');

COMMIT;
