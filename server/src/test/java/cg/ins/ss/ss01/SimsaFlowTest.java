package cg.ins.ss.ss01;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxPlatformData;
import cg.test.NxTestSupport;

/**
 * 심사 등록 (ss01_001_t) 시나리오 테스트.
 *
 * seed
 *  SG2026120300003 — 배정(20), 담당 A0001, VERSION 0
 *  SG2026120400004 — 심사중(30), 담당 A0001, 심사 행 없음, 계약 보장한도 50,000,000, VERSION 0
 *  SG2026120500005 — 결재요청(40), 담당 A0002
 */
class SimsaFlowTest extends NxTestSupport {

	private static final String SELECT  = "/ss01_001_t/selectMain.do";
	private static final String START   = "/ss01_001_t/saveStart.do";
	private static final String SAVE    = "/ss01_001_t/saveMain.do";
	private static final String REQUEST = "/ss01_001_t/saveRequest.do";

	private static final String BAEJEONG = "SG2026120300003";
	private static final String SIMSA    = "SG2026120400004";

	private static String xml(String sagoNo, int version, String... extra) {
		List<String> kv = new ArrayList<>(List.of(
				"PGM_ID", "ss01_001_t", "SAGO_NO", sagoNo, "VERSION_NO", String.valueOf(version)));
		kv.addAll(List.of(extra));
		return nxParams(kv.toArray(new String[0]));
	}

	/** 정상 심사 내용: 손해 1,700,000 - 자기부담 200,000 = 지급예정 1,500,000 */
	private static String simsaXml(String sagoNo, int version, String... extra) {
		List<String> kv = new ArrayList<>(List.of(
				"SONHAE_AMT", "1700000", "JAGI_BUDAM_AMT", "200000", "SIMSA_GYEOLGWA_CD", "01",
				"SIMSA_UIGYEON", "진단서·영수증 확인. 치료비 인정"));
		kv.addAll(List.of(extra));
		return xml(sagoNo, version, kv.toArray(new String[0]));
	}

	private String sangtae(String sagoNo) {
		return jdbc.queryForObject("SELECT SANGTAE_CD FROM SG_SAGO_M WHERE SAGO_NO = ?", String.class, sagoNo);
	}

	private int version(String sagoNo) {
		return jdbc.queryForObject("SELECT VERSION_NO FROM SG_SAGO_M WHERE SAGO_NO = ?", Integer.class, sagoNo);
	}

	private int simsaCnt(String sagoNo) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM SS_SIMSA_M WHERE SAGO_NO = ?", Integer.class, sagoNo);
	}

	private Map<String, Object> simsa(String sagoNo) {
		return jdbc.queryForMap("SELECT * FROM SS_SIMSA_M WHERE SAGO_NO = ?", sagoNo);
	}

	private String lastHistSayu(String sagoNo) {
		return jdbc.queryForObject("SELECT SAYU FROM SS_SANGTAE_H WHERE SAGO_NO = ? AND HIST_SEQ = "
				+ "(SELECT MAX(HIST_SEQ) FROM SS_SANGTAE_H WHERE SAGO_NO = ?)", String.class, sagoNo, sagoNo);
	}

	private static void assertOk(NxPlatformData pd) {
		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
	}

	/* ------------------------------------------------------------------ 조회 */

	@Test
	@DisplayName("조회: 사정사는 자기 배정 건만 (심사중 먼저), 관리자는 전체")
	void selectScope() throws Exception {
		List<Map<String, Object>> a1 = rows(call(SELECT, xml("", 0), login("A0001")), "dsResult");
		assertThat(a1).extracting(r -> r.get("SAGO_NO")).containsExactly(SIMSA, BAEJEONG);
		assertThat(a1.get(0).get("BOJANG_HANDO_AMT")).isNotNull();

		List<Map<String, Object>> a3 = rows(call(SELECT, xml("", 0), login("A0003")), "dsResult");
		assertThat(a3).isEmpty();

		List<Map<String, Object>> admin = rows(call(SELECT, xml("", 0), login("Z0001")), "dsResult");
		assertThat(admin).extracting(r -> r.get("SAGO_NO")).contains(SIMSA, BAEJEONG, "SG2026120500005");
	}

	/* ------------------------------------------------------------------ 심사 시작 */

	@Test
	@DisplayName("심사 시작: 20→30, 버전 증가, 이력")
	void start() throws Exception {
		assertOk(call(START, xml(BAEJEONG, 0), login("A0001")));

		assertThat(sangtae(BAEJEONG)).isEqualTo("30");
		assertThat(version(BAEJEONG)).isEqualTo(1);
		assertThat(lastHistSayu(BAEJEONG)).isEqualTo("심사 시작");
	}

	@Test
	@DisplayName("심사 시작: 다른 사정사의 배정 건은 '대상 없음'과 같은 메시지, 상태 그대로")
	void startOthersClaim() throws Exception {
		NxPlatformData pd = call(START, xml(BAEJEONG, 0), login("A0002"));

		assertThat(errorMsg(pd)).contains("대상이 없거나 권한이 없습니다");
		assertThat(sangtae(BAEJEONG)).isEqualTo("20");
	}

	@Test
	@DisplayName("심사 시작: 관리자는 조회만 가능 (심사자는 배정된 사정사)")
	void adminCannotSimsa() throws Exception {
		NxPlatformData pd = call(START, xml(BAEJEONG, 0), login("Z0001"));

		assertThat(errorMsg(pd)).contains("권한이 없습니다");
		assertThat(sangtae(BAEJEONG)).isEqualTo("20");
	}

	@Test
	@DisplayName("심사 시작: 이미 심사중이면 거부")
	void startTwice() throws Exception {
		NxPlatformData pd = call(START, xml(SIMSA, 0), login("A0001"));

		assertThat(errorMsg(pd)).contains("'심사중' 상태에서는 '심사중'");
	}

	/* ------------------------------------------------------------------ 저장 */

	@Test
	@DisplayName("저장: 심사 행 생성, 지급예정액은 클라이언트 값이 아니라 서버 계산, 심사자 = 세션 사용자, 상태 유지·버전 증가")
	void saveCalculatesAmount() throws Exception {
		assertOk(call(SAVE, simsaXml(SIMSA, 0, "JIGEUP_YEJEONG_AMT", "99999999", "SIMSA_ID", "A0002"), login("A0001")));

		Map<String, Object> m = simsa(SIMSA);
		assertThat((BigDecimal) m.get("JIGEUP_YEJEONG_AMT")).isEqualByComparingTo("1500000");
		assertThat(m.get("SIMSA_ID")).isEqualTo("A0001");
		assertThat(sangtae(SIMSA)).isEqualTo("30");
		assertThat(version(SIMSA)).isEqualTo(1);
	}

	@Test
	@DisplayName("저장 두 번: 두 번째는 UPDATE (행 1개), 결과 미선택 임시 저장 허용")
	void saveTwice() throws Exception {
		MockHttpSession s = login("A0001");
		assertOk(call(SAVE, xml(SIMSA, 0, "SONHAE_AMT", "1000000"), s));
		assertOk(call(SAVE, simsaXml(SIMSA, 1), s));

		assertThat(simsaCnt(SIMSA)).isEqualTo(1);
		assertThat((BigDecimal) simsa(SIMSA).get("SONHAE_AMT")).isEqualByComparingTo("1700000");
	}

	@Test
	@DisplayName("저장: 부지급이면 지급예정액 0")
	void saveBujigeup() throws Exception {
		assertOk(call(SAVE, simsaXml(SIMSA, 0, "SIMSA_GYEOLGWA_CD", "02"), login("A0001")));

		assertThat((BigDecimal) simsa(SIMSA).get("JIGEUP_YEJEONG_AMT")).isEqualByComparingTo("0");
	}

	@Test
	@DisplayName("검증: 자기부담금 > 손해액, 보장한도 초과, 숫자 아님, 음수 → 저장 안 됨")
	void validation() throws Exception {
		MockHttpSession s = login("A0001");

		assertThat(errorMsg(call(SAVE, simsaXml(SIMSA, 0, "JAGI_BUDAM_AMT", "1800000"), s)))
				.contains("자기부담금이 손해액보다 클 수 없습니다");
		assertThat(errorMsg(call(SAVE, simsaXml(SIMSA, 0, "SONHAE_AMT", "60000000"), s)))
				.contains("계약 보장한도(50,000,000원)를 넘습니다");
		assertThat(errorMsg(call(SAVE, simsaXml(SIMSA, 0, "SONHAE_AMT", "abc"), s)))
				.contains("손해액은(는) 숫자로 입력하세요");
		assertThat(errorMsg(call(SAVE, simsaXml(SIMSA, 0, "JAGI_BUDAM_AMT", "-1"), s)))
				.contains("0원 이상");
		assertThat(errorMsg(call(SAVE, simsaXml(SIMSA, 0, "SIMSA_GYEOLGWA_CD", "09"), s)))
				.contains("심사 결과 코드가 올바르지 않습니다");

		assertThat(simsaCnt(SIMSA)).isZero();
		assertThat(version(SIMSA)).isZero();
	}

	@Test
	@DisplayName("낙관적 락: 오래된 버전으로 저장하면 거부 (두 창에서 동시에 수정)")
	void staleVersion() throws Exception {
		MockHttpSession s = login("A0001");
		assertOk(call(SAVE, simsaXml(SIMSA, 0), s));

		NxPlatformData pd = call(SAVE, simsaXml(SIMSA, 0, "SONHAE_AMT", "900000", "JAGI_BUDAM_AMT", "0"), s);

		assertThat(errorMsg(pd)).contains("다른 사용자가 먼저 처리했습니다");
		assertThat((BigDecimal) simsa(SIMSA).get("SONHAE_AMT")).isEqualByComparingTo("1700000");
	}

	@Test
	@DisplayName("배정 상태(20)에서는 심사 내용 저장 불가 → 심사 시작 먼저")
	void saveBeforeStart() throws Exception {
		NxPlatformData pd = call(SAVE, simsaXml(BAEJEONG, 0), login("A0001"));

		assertThat(errorMsg(pd)).contains("심사중 상태에서만");
		assertThat(simsaCnt(BAEJEONG)).isZero();
	}

	/* ------------------------------------------------------------------ 결재요청 */

	@Test
	@DisplayName("결재요청: 저장과 30→40을 한 번에, 이력에 결과·금액")
	void request() throws Exception {
		assertOk(call(REQUEST, simsaXml(SIMSA, 0), login("A0001")));

		assertThat(sangtae(SIMSA)).isEqualTo("40");
		assertThat((BigDecimal) simsa(SIMSA).get("JIGEUP_YEJEONG_AMT")).isEqualByComparingTo("1500000");
		assertThat(lastHistSayu(SIMSA)).isEqualTo("결재요청 (지급 1,500,000원)");
	}

	@Test
	@DisplayName("결재요청 필수: 결과·의견 없음, 지급인데 0원 → 거부, 아무것도 저장 안 됨")
	void requestRequired() throws Exception {
		MockHttpSession s = login("A0001");

		assertThat(errorMsg(call(REQUEST, simsaXml(SIMSA, 0, "SIMSA_GYEOLGWA_CD", ""), s)))
				.contains("심사 결과(지급/부지급)를 선택해야");
		assertThat(errorMsg(call(REQUEST, simsaXml(SIMSA, 0, "SIMSA_UIGYEON", ""), s)))
				.contains("심사의견은(는) 필수입력항목입니다");
		assertThat(errorMsg(call(REQUEST, simsaXml(SIMSA, 0, "SONHAE_AMT", "200000"), s)))
				.contains("지급예정액이 0원");

		assertThat(sangtae(SIMSA)).isEqualTo("30");
		assertThat(simsaCnt(SIMSA)).isZero();
	}

	/* ------------------------------------------------------------------ 전체 흐름 */

	@Test
	@DisplayName("전체 흐름: 심사 시작 → 저장 → 결재요청 → 팀장 승인 → 지급액 = 서버가 계산한 지급예정액")
	void endToEnd() throws Exception {
		MockHttpSession a = login("A0001");
		assertOk(call(START, xml(BAEJEONG, 0), a));
		assertOk(call(SAVE, simsaXml(BAEJEONG, 1, "SONHAE_AMT", "1250000", "JAGI_BUDAM_AMT", "250000"), a));
		assertOk(call(REQUEST, simsaXml(BAEJEONG, 2, "SONHAE_AMT", "1250000", "JAGI_BUDAM_AMT", "250000"), a));
		assertThat(sangtae(BAEJEONG)).isEqualTo("40");

		NxPlatformData ap = call("/ss01_002_t/saveApprove.do", nxParams(
				"PGM_ID", "ss01_002_t", "SAGO_NO", BAEJEONG, "VERSION_NO", "3", "IDEM_KEY", "KEY-E2E-00001",
				"EUNHAENG_CD", "004", "GYEJWA_NO", "123-45-678901", "YEGEUMJU_NM", "사아자"), login("M0001"));

		assertOk(ap);
		assertThat(sangtae(BAEJEONG)).isEqualTo("50");
		assertThat(jdbc.queryForObject("SELECT JIGEUP_AMT FROM JG_JIGEUP_M WHERE SAGO_NO = ?", BigDecimal.class, BAEJEONG))
				.isEqualByComparingTo("1000000");
	}

	@Test
	@DisplayName("반려 후 재요청: 최근 반려 사유가 조회되고, 수정해서 다시 결재요청 가능")
	void rejectAndResubmit() throws Exception {
		MockHttpSession a = login("A0001");
		assertOk(call(REQUEST, simsaXml(SIMSA, 0), a));
		assertOk(call("/ss01_002_t/saveReject.do",
				nxParams("PGM_ID", "ss01_002_t", "SAGO_NO", SIMSA, "VERSION_NO", "1", "SAYU", "자기부담금 재확인 필요"),
				login("M0001")));

		Map<String, Object> row = rows(call(SELECT, xml("", 0), a), "dsResult").stream()
				.filter(r -> SIMSA.equals(r.get("SAGO_NO"))).findFirst().orElseThrow();
		assertThat(row.get("SANGTAE_CD")).isEqualTo("30");
		assertThat(row.get("BANRYEO_SAYU")).asString().contains("자기부담금 재확인 필요");

		assertOk(call(REQUEST, simsaXml(SIMSA, 2, "JAGI_BUDAM_AMT", "300000"), a));
		assertThat(sangtae(SIMSA)).isEqualTo("40");
		assertThat((BigDecimal) simsa(SIMSA).get("JIGEUP_YEJEONG_AMT")).isEqualByComparingTo("1400000");
	}
}
