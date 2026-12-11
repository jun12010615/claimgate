package cg.ins.sg.sg01;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxPlatformData;
import cg.test.NxTestSupport;

/**
 * 사고 접수·배정 화면 시나리오 테스트.
 * 넥사크로가 보내는 것과 같은 XML로 실제 Controller → Service → MyBatis → DB(H2 Oracle 모드)까지 호출한다.
 */
class Sg01001tFlowTest extends NxTestSupport {

	private static final String SELECT = "/sg01_001_t/selectMain.do";
	private static final String SAVE   = "/sg01_001_t/saveMain.do";

	/** seed: SG2026120100001 (접수, 미배정, VERSION 0) */
	private static final String SAGO_JEOPSU   = "SG2026120100001";
	/** seed: SG2026120300003 (배정 A0001, VERSION 0) */
	private static final String SAGO_BAEJEONG = "SG2026120300003";

	private NxPlatformData save(MockHttpSession s, Map<String, Object> row) throws Exception {
		return call(SAVE, nxDataset("dsMain", List.of(row), "PGM_ID", "sg01_001_t"), s);
	}

	private String sangtae(String sagoNo) {
		return jdbc.queryForObject("SELECT SANGTAE_CD FROM SG_SAGO_M WHERE SAGO_NO = ?", String.class, sagoNo);
	}

	private int histCnt(String sagoNo) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM SS_SANGTAE_H WHERE SAGO_NO = ?", Integer.class, sagoNo);
	}

	/** 배정 요청 행 (넥사크로 그리드에서 담당자만 바꾼 UPDATE 행) */
	private Map<String, Object> baejeongRow(String sagoNo, String sangtae, String damdang, int version) {
		Map<String, Object> cur = jdbc.queryForMap(
				"SELECT JEUNGGWON_NO, PIBOHEOMJA_NM, SAGO_DT, SAGO_YUHYEONG_CD, SAGO_NAEYONG, CHEONGGU_AMT FROM SG_SAGO_M WHERE SAGO_NO = ?", sagoNo);
		Map<String, Object> r = row("_ROWTYPE", "U", "SAGO_NO", sagoNo, "SANGTAE_CD", sangtae,
				"DAMDANG_NO", damdang, "VERSION_NO", version);
		r.putAll(cur);
		return r;
	}

	@Test
	@DisplayName("조회: 기간 내 사고 목록, 연락처는 마스킹, 접수취소 제외")
	void selectMain() throws Exception {
		NxPlatformData pd = call(SELECT, nxParams("JEOPSU_DT_FROM", "20261201", "JEOPSU_DT_TO", "20261231"), login("R0001"));

		assertThat(errorCode(pd)).isEqualTo(NxErrorCode.OK);
		List<Map<String, Object>> rows = rows(pd, "dsResult");
		assertThat(rows).hasSize(5);
		assertThat(rows).extracting(r -> r.get("PIBOHEOMJA_TEL_MASK")).contains("010-****-2222");
		assertThat(rows.get(0)).doesNotContainKey("PIBOHEOMJA_TEL");
	}

	@Test
	@DisplayName("조회: 기간이 1년을 넘으면 거부")
	void selectMainPeriodLimit() throws Exception {
		NxPlatformData pd = call(SELECT, nxParams("JEOPSU_DT_FROM", "20240101", "JEOPSU_DT_TO", "20261231"), login("R0001"));

		assertThat(errorMsg(pd)).isEqualTo("조회기간은 최대 1년입니다.");
	}

	@Test
	@DisplayName("접수: 사고번호·접수일자는 서버가 정하고, 등록자는 세션 사용자 (클라이언트가 보낸 INS_ID 무시)")
	void insert() throws Exception {
		NxPlatformData pd = save(login("R0001"), row("_ROWTYPE", "I",
				"JEUNGGWON_NO", "P-AU-2026-000999", "PIBOHEOMJA_NM", "신규고객", "PIBOHEOMJA_TEL", "010-1234-5678",
				"SAGO_DT", "20261210", "SAGO_YUHYEONG_CD", "01", "CHEONGGU_AMT", 500000,
				"SAGO_NO", "HACK0000000001", "INS_ID", "Z0001"));

		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
		Map<String, Object> saved = jdbc.queryForMap("SELECT * FROM SG_SAGO_M WHERE PIBOHEOMJA_NM = '신규고객'");
		assertThat((String) saved.get("SAGO_NO")).startsWith("SG").hasSize(15).isNotEqualTo("HACK0000000001");
		assertThat(saved.get("INS_ID")).isEqualTo("R0001");
		assertThat(saved.get("INS_PGM")).isEqualTo("Nsg01_001_t");
		assertThat(saved.get("SANGTAE_CD")).isEqualTo("10");
		assertThat(histCnt((String) saved.get("SAGO_NO"))).isEqualTo(1);
	}

	@Test
	@DisplayName("접수 검증: 미래 사고일자, 존재하지 않는 사고유형, 원 단위가 아닌 금액, 바이트 초과")
	void insertValidation() throws Exception {
		MockHttpSession s = login("R0001");
		Map<String, Object> base = row("_ROWTYPE", "I", "JEUNGGWON_NO", "P-AU-2026-000999", "PIBOHEOMJA_NM", "검증",
				"SAGO_DT", "20261210", "SAGO_YUHYEONG_CD", "01", "CHEONGGU_AMT", 1000);

		Map<String, Object> future = new java.util.LinkedHashMap<>(base);
		future.put("SAGO_DT", "29991231");
		assertThat(errorMsg(save(s, future))).contains("사고일자가 접수일자보다 클 수 없습니다");

		Map<String, Object> badCode = new java.util.LinkedHashMap<>(base);
		badCode.put("SAGO_YUHYEONG_CD", "77");
		assertThat(errorMsg(save(s, badCode))).contains("사고유형 코드가 올바르지 않습니다");

		Map<String, Object> decimal = new java.util.LinkedHashMap<>(base);
		decimal.put("CHEONGGU_AMT", new BigDecimal("1000.5"));
		assertThat(errorMsg(save(s, decimal))).contains("원 단위");

		Map<String, Object> tooLong = new java.util.LinkedHashMap<>(base);
		tooLong.put("PIBOHEOMJA_NM", "가".repeat(17));   // 51바이트 > 50
		assertThat(errorMsg(save(s, tooLong))).contains("너무 깁니다");

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SG_SAGO_M WHERE PIBOHEOMJA_NM LIKE '검증%'", Integer.class)).isZero();
	}

	@Test
	@DisplayName("배정: 팀장이 자기 팀 사정사를 배정 → 10→20, 버전 +1, 이력 기록")
	void baejeong() throws Exception {
		NxPlatformData pd = save(login("M0001"), baejeongRow(SAGO_JEOPSU, "10", "A0002", 0));

		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
		assertThat(sangtae(SAGO_JEOPSU)).isEqualTo("20");
		assertThat(jdbc.queryForObject("SELECT VERSION_NO FROM SG_SAGO_M WHERE SAGO_NO = ?", Integer.class, SAGO_JEOPSU)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT SAYU FROM SS_SANGTAE_H WHERE SAGO_NO = ? AND AFTER_SANGTAE_CD = '20'", String.class, SAGO_JEOPSU))
				.isEqualTo("배정 A0002");
	}

	@Test
	@DisplayName("재배정: 20→20, 사유에 이전·이후 담당자")
	void jaebaejeong() throws Exception {
		NxPlatformData pd = save(login("M0001"), baejeongRow(SAGO_BAEJEONG, "20", "A0002", 0));

		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
		assertThat(jdbc.queryForObject("SELECT SAYU FROM SS_SANGTAE_H WHERE SAGO_NO = ? ORDER BY HIST_SEQ DESC FETCH FIRST 1 ROWS ONLY", String.class, SAGO_BAEJEONG))
				.isEqualTo("재배정 A0001 → A0002");
	}

	@Test
	@DisplayName("배정 권한: 접수담당은 배정 불가, 팀장은 다른 팀 사정사 배정 불가")
	void baejeongAuth() throws Exception {
		NxPlatformData byJeopsu = save(login("R0001"), baejeongRow(SAGO_JEOPSU, "10", "A0001", 0));
		assertThat(errorMsg(byJeopsu)).contains("손해사정사 배정 권한이 없습니다");

		NxPlatformData otherTeam = save(login("M0001"), baejeongRow(SAGO_JEOPSU, "10", "A0003", 0));
		assertThat(errorMsg(otherTeam)).contains("배정할 수 없는 손해사정사");

		assertThat(sangtae(SAGO_JEOPSU)).isEqualTo("10");
	}

	@Test
	@DisplayName("동시 수정: 같은 버전을 본 두 팀장 중 먼저 저장한 사람만 성공")
	void optimisticLock() throws Exception {
		MockHttpSession teamjang1 = login("M0001");
		MockHttpSession teamjang2 = login("M0002");
		Map<String, Object> seenBy1 = baejeongRow(SAGO_JEOPSU, "10", "A0001", 0);
		Map<String, Object> seenBy2 = baejeongRow(SAGO_JEOPSU, "10", "A0002", 0);

		assertThat(errorCode(save(teamjang1, seenBy1))).isEqualTo(NxErrorCode.OK);
		NxPlatformData late = save(teamjang2, seenBy2);

		assertThat(errorMsg(late)).contains("다른 사용자가 먼저 변경했습니다");
		assertThat(jdbc.queryForObject("SELECT DAMDANG_NO FROM SG_SAGO_M WHERE SAGO_NO = ?", String.class, SAGO_JEOPSU)).isEqualTo("A0001");
	}

	@Test
	@DisplayName("한 번에 저장: 한 행이라도 실패하면 앞에서 처리한 행까지 전부 롤백")
	void rollbackAll() throws Exception {
		int before = jdbc.queryForObject("SELECT COUNT(*) FROM SG_SAGO_M", Integer.class);
		int histBefore = jdbc.queryForObject("SELECT COUNT(*) FROM SS_SANGTAE_H", Integer.class);

		Map<String, Object> okChwiso = row("_ROWTYPE", "D", "SAGO_NO", "SG2026120200002", "VERSION_NO", 0);
		Map<String, Object> okInsert = row("_ROWTYPE", "I", "JEUNGGWON_NO", "P-AU-2026-000999", "PIBOHEOMJA_NM", "정상행",
				"SAGO_DT", "20261210", "SAGO_YUHYEONG_CD", "01", "CHEONGGU_AMT", 1000);
		Map<String, Object> badInsert = row("_ROWTYPE", "I", "JEUNGGWON_NO", "P-AU-2026-000999", "PIBOHEOMJA_NM", "오류행",
				"SAGO_DT", "20261210", "SAGO_YUHYEONG_CD", "01");   // 청구금액 누락

		NxPlatformData pd = call(SAVE, nxDataset("dsMain", List.of(okChwiso, okInsert, badInsert), "PGM_ID", "sg01_001_t"), login("R0001"));

		assertThat(errorMsg(pd)).contains("청구금액 은(는) 필수입력항목입니다");
		assertThat(sangtae("SG2026120200002")).as("앞서 처리한 접수취소도 롤백").isEqualTo("10");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SG_SAGO_M", Integer.class)).isEqualTo(before);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SS_SANGTAE_H", Integer.class)).isEqualTo(histBefore);
	}

	@Test
	@DisplayName("접수취소: 접수 상태만 가능 (10→99), 배정된 건은 상태 전이 규칙으로 거부")
	void chwiso() throws Exception {
		MockHttpSession s = login("R0001");

		assertThat(errorCode(save(s, row("_ROWTYPE", "D", "SAGO_NO", SAGO_JEOPSU, "VERSION_NO", 0)))).isEqualTo(NxErrorCode.OK);
		assertThat(sangtae(SAGO_JEOPSU)).isEqualTo("99");

		NxPlatformData pd = save(s, row("_ROWTYPE", "D", "SAGO_NO", SAGO_BAEJEONG, "VERSION_NO", 0));
		assertThat(errorMsg(pd)).isEqualTo("'배정' 상태에서는 '접수취소'(으)로 변경할 수 없습니다.");
	}

	@Test
	@DisplayName("접수 내용 수정은 접수 상태에서만 (배정 후에는 거부)")
	void updateContentOnlyInJeopsu() throws Exception {
		Map<String, Object> r = baejeongRow(SAGO_BAEJEONG, "20", "A0001", 0);
		r.put("CHEONGGU_AMT", 9_999_999);

		NxPlatformData pd = save(login("R0001"), r);

		assertThat(errorMsg(pd)).contains("접수 상태에서만 접수 내용을 수정할 수 있습니다");
	}
}
