package cg.ins.jg.jg01;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;

import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxPlatformData;
import cg.ins.jg.batch.JigeupDaesaBatch;
import cg.test.NxTestSupport;

/**
 * 지급 현황·일일 대사 시나리오 테스트.
 *
 * 정상 흐름은 seed SG2026120500005 (결재요청 40, 지급예정 1,800,000)를 실제 API로 승인해서 만든다.
 * 이상 사례는 지난 기준일(20261210)에 지급 지시·은행 결과를 직접 넣어 만든다.
 */
class JigeupDaesaFlowTest extends NxTestSupport {

	private static final String SEND   = "/jg01_001_t/saveSend.do";
	private static final String MOCK   = "/jg01_001_t/saveMockBank.do";
	private static final String DAESA  = "/jg01_001_t/saveDaesa.do";
	private static final String SELECT_DAESA = "/jg01_001_t/selectDaesa.do";

	private static final String SAGO   = "SG2026120500005";
	private static final String PAST   = "20261210";
	private static final String TODAY  = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);

	@Autowired
	private JigeupDaesaBatch batch;

	/* ------------------------------------------------------------------ 도우미 */

	private static String p(String... kv) {
		String[] all = new String[kv.length + 2];
		all[0] = "PGM_ID";
		all[1] = "jg01_001_t";
		System.arraycopy(kv, 0, all, 2, kv.length);
		return nxParams(all);
	}

	private static void assertOk(NxPlatformData pd) {
		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
	}

	/** 실제 결재 API로 SG2026120500005 승인 → 지급 지시 1건. 지급번호 반환 */
	private String approve() throws Exception {
		NxPlatformData pd = call("/ss01_002_t/saveApprove.do", nxParams(
				"PGM_ID", "ss01_002_t", "SAGO_NO", SAGO, "VERSION_NO", "0", "IDEM_KEY", "KEY-DAESA-0001",
				"EUNHAENG_CD", "088", "GYEJWA_NO", "110-123-456789", "YEGEUMJU_NM", "파하가"), login("M0001"));
		assertOk(pd);
		return (String) rows(pd, "dsResult").get(0).get("JIGEUP_NO");
	}

	private Map<String, Object> jigeup(String jigeupNo) {
		return jdbc.queryForMap("SELECT * FROM JG_JIGEUP_M WHERE JIGEUP_NO = ?", jigeupNo);
	}

	private String sangtae(String sagoNo) {
		return jdbc.queryForObject("SELECT SANGTAE_CD FROM SG_SAGO_M WHERE SAGO_NO = ?", String.class, sagoNo);
	}

	private Map<String, String> daesaCodes(String dt) {
		return jdbc.queryForList("SELECT JIGEUP_NO, DAESA_GYEOLGWA_CD FROM JG_DAESA_H WHERE DAESA_DT = ?", dt).stream()
				.collect(Collectors.toMap(r -> (String) r.get("JIGEUP_NO"), r -> (String) r.get("DAESA_GYEOLGWA_CD")));
	}

	private int wanryoHistCnt(String sagoNo) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM SS_SANGTAE_H WHERE SAGO_NO = ? AND AFTER_SANGTAE_CD = '60'",
				Integer.class, sagoNo);
	}

	/** 지난 기준일 이상 사례용: 사고를 지급대기(50)로 두고 지급요청(02) 지시를 직접 넣음 */
	private void order(String jigeupNo, String sagoNo, long amt) {
		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '50' WHERE SAGO_NO = ?", sagoNo);
		jdbc.update("INSERT INTO JG_JIGEUP_M (JIGEUP_NO, SAGO_NO, IDEM_KEY, JIGEUP_AMT, JIGEUP_SANGTAE_CD, YOCHEONG_DT) "
				+ "VALUES (?, ?, ?, ?, '02', ?)", jigeupNo, sagoNo, "IDEM-" + jigeupNo, amt, PAST);
	}

	private void bank(String georaeNo, String jigeupNo, long amt, String dt, String rslt) {
		jdbc.update("INSERT INTO JG_EUNHAENG_RSLT_M (GEORAE_NO, JIGEUP_NO, CHEORI_AMT, CHEORI_DT, RSLT_CD) VALUES (?, ?, ?, ?, ?)",
				georaeNo, jigeupNo, amt, dt, rslt);
	}

	/* ------------------------------------------------------------------ 정상 흐름 */

	@Test
	@DisplayName("정상 흐름: 승인 → 은행 전송(01→02) → 모의 은행 → 대사 일치 → 지급완료(03), 사고 50→60, 이력")
	void happyPath() throws Exception {
		String jigeupNo = approve();
		assertThat(jigeup(jigeupNo).get("JIGEUP_SANGTAE_CD")).isEqualTo("01");
		MockHttpSession z = login("Z0001");

		NxPlatformData send = call(SEND, p(), z);
		assertOk(send);
		assertThat(send.getVariable("CNT")).isEqualTo("1");
		assertThat(jigeup(jigeupNo)).containsEntry("JIGEUP_SANGTAE_CD", "02").containsEntry("YOCHEONG_DT", TODAY);

		NxPlatformData mock = call(MOCK, p(), z);
		assertOk(mock);
		assertThat(mock.getVariable("CNT")).isEqualTo("1");

		NxPlatformData pd = call(DAESA, p("DAESA_DT", TODAY), z);
		assertOk(pd);
		Map<String, Object> summary = rows(pd, "dsResult").get(0);
		assertThat(summary.get("ILCHI_CNT").toString()).isEqualTo("1");
		assertThat(summary.get("ICHANG_CNT").toString()).isEqualTo("0");
		assertThat(summary.get("WANRYO_CNT").toString()).isEqualTo("1");

		assertThat(jigeup(jigeupNo).get("JIGEUP_SANGTAE_CD")).isEqualTo("03");
		assertThat(jigeup(jigeupNo).get("WANRYO_DT")).isNotNull();
		assertThat(sangtae(SAGO)).isEqualTo("60");
		assertThat(wanryoHistCnt(SAGO)).isEqualTo(1);
	}

	@Test
	@DisplayName("재실행: 같은 기준일로 다시 돌려도 결과 1줄, 지급완료·이력은 한 번만, 실행 횟수만 증가")
	void rerunIsIdempotent() throws Exception {
		approve();
		MockHttpSession z = login("Z0001");
		call(SEND, p(), z);
		call(MOCK, p(), z);
		assertOk(call(DAESA, p("DAESA_DT", TODAY), z));

		NxPlatformData again = call(DAESA, p("DAESA_DT", TODAY), z);

		assertOk(again);
		assertThat(rows(again, "dsResult").get(0).get("WANRYO_CNT").toString()).isEqualTo("0");
		assertThat(daesaCodes(TODAY)).hasSize(1);
		assertThat(wanryoHistCnt(SAGO)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT SILHAENG_CNT FROM JG_DAESA_M WHERE DAESA_DT = ?", Integer.class, TODAY))
				.isEqualTo(2);
	}

	@Test
	@DisplayName("두 번 전송·두 번 모의 처리해도 은행 결과는 1건 (조건부 UPDATE, NOT EXISTS)")
	void sendAndMockTwice() throws Exception {
		approve();
		MockHttpSession z = login("Z0001");
		call(SEND, p(), z);
		assertThat(call(SEND, p(), z).getVariable("CNT")).isEqualTo("0");
		call(MOCK, p(), z);
		assertThat(call(MOCK, p(), z).getVariable("CNT")).isEqualTo("0");

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM JG_EUNHAENG_RSLT_M", Integer.class)).isEqualTo(1);
	}

	/* ------------------------------------------------------------------ 이상 사례 */

	@Test
	@DisplayName("이상 분류: 일치·금액불일치·결과누락·중복·처리실패·지시누락 → 일치만 완료, 실패는 09, 나머지는 02 유지")
	void anomalies() throws Exception {
		order("JG2026121000001", "SG2026120100001", 500_000);    // 일치
		order("JG2026121000002", "SG2026120200002", 800_000);    // 금액불일치
		order("JG2026121000003", "SG2026120300003", 1_200_000);  // 은행결과누락
		order("JG2026121000004", "SG2026120400004", 300_000);    // 은행중복처리
		order("JG2026121000005", "SG2026120500005", 650_000);    // 은행처리실패
		bank("B001", "JG2026121000001", 500_000, PAST, "00");
		bank("B002", "JG2026121000002", 880_000, PAST, "00");
		bank("B004", "JG2026121000004", 300_000, PAST, "00");
		bank("B005", "JG2026121000004", 300_000, PAST, "00");
		bank("B006", "JG2026121000005", 650_000, PAST, "51");
		bank("B099", "JG2026121000099", 450_000, PAST, "00");    // 지급지시누락

		NxPlatformData pd = call(DAESA, p("DAESA_DT", PAST), login("Z0001"));

		assertOk(pd);
		assertThat(daesaCodes(PAST)).containsExactlyInAnyOrderEntriesOf(Map.of(
				"JG2026121000001", "01", "JG2026121000002", "02", "JG2026121000003", "03",
				"JG2026121000004", "06", "JG2026121000005", "05", "JG2026121000099", "04"));
		Map<String, Object> summary = rows(pd, "dsResult").get(0);
		assertThat(summary.get("CHONG_CNT").toString()).isEqualTo("6");
		assertThat(summary.get("ICHANG_CNT").toString()).isEqualTo("5");

		assertThat(jigeup("JG2026121000001").get("JIGEUP_SANGTAE_CD")).isEqualTo("03");
		assertThat(sangtae("SG2026120100001")).isEqualTo("60");
		assertThat(jigeup("JG2026121000005").get("JIGEUP_SANGTAE_CD")).isEqualTo("09");
		assertThat(sangtae("SG2026120500005")).isEqualTo("50");   // 실패 → 사고는 지급대기 그대로 (재지급 검토)
		for (String no : List.of("JG2026121000002", "JG2026121000003", "JG2026121000004")) {
			assertThat(jigeup(no).get("JIGEUP_SANGTAE_CD")).as(no).isEqualTo("02");
		}
	}

	@Test
	@DisplayName("조회: 위험한 이상부터 (지시누락 → 중복 → 금액불일치 → … → 일치), 차액, 실행 요약")
	void selectDaesaOrder() throws Exception {
		order("JG2026121000001", "SG2026120100001", 500_000);
		order("JG2026121000002", "SG2026120200002", 800_000);
		bank("B001", "JG2026121000001", 500_000, PAST, "00");
		bank("B002", "JG2026121000002", 880_000, PAST, "00");
		bank("B099", "JG2026121000099", 450_000, PAST, "00");
		MockHttpSession z = login("Z0001");
		call(DAESA, p("DAESA_DT", PAST), z);

		NxPlatformData pd = call(SELECT_DAESA, p("DAESA_DT", PAST), z);

		List<Map<String, Object>> list = rows(pd, "dsDaesa");
		assertThat(list).extracting(r -> r.get("DAESA_GYEOLGWA_CD")).containsExactly("04", "02", "01");
		assertThat((BigDecimal) list.get(1).get("CHA_AMT")).isEqualByComparingTo("80000");
		assertThat(rows(pd, "dsDaesaM").get(0)).containsEntry("SILHAENG_ID", "Z0001");
	}

	@Test
	@DisplayName("늦게 온 은행 결과: 처음엔 결과누락 → 결과 적재 후 재실행하면 일치로 바뀌고 지급완료")
	void lateBankResult() throws Exception {
		order("JG2026121000001", "SG2026120100001", 500_000);
		MockHttpSession z = login("Z0001");
		call(DAESA, p("DAESA_DT", PAST), z);
		assertThat(daesaCodes(PAST)).containsEntry("JG2026121000001", "03");
		assertThat(sangtae("SG2026120100001")).isEqualTo("50");

		bank("B001", "JG2026121000001", 500_000, PAST, "00");
		call(DAESA, p("DAESA_DT", PAST), z);

		assertThat(daesaCodes(PAST)).containsEntry("JG2026121000001", "01");
		assertThat(sangtae("SG2026120100001")).isEqualTo("60");
	}

	@Test
	@DisplayName("데이터 이상: 지급은 02인데 사고가 50이 아니면 기준일 전체를 되돌린다 (부분 확정 금지)")
	void inconsistentSagoRollsBackAll() throws Exception {
		order("JG2026121000001", "SG2026120100001", 500_000);
		order("JG2026121000002", "SG2026120200002", 800_000);
		bank("B001", "JG2026121000001", 500_000, PAST, "00");
		bank("B002", "JG2026121000002", 800_000, PAST, "00");
		jdbc.update("UPDATE SG_SAGO_M SET SANGTAE_CD = '40' WHERE SAGO_NO = 'SG2026120200002'");

		NxPlatformData pd = call(DAESA, p("DAESA_DT", PAST), login("Z0001"));

		assertThat(errorCode(pd)).isEqualTo(NxErrorCode.SYSTEM_ERROR);
		assertThat(jigeup("JG2026121000001").get("JIGEUP_SANGTAE_CD")).isEqualTo("02");
		assertThat(sangtae("SG2026120100001")).isEqualTo("50");
		assertThat(daesaCodes(PAST)).isEmpty();
	}

	/* ------------------------------------------------------------------ 권한·입력 */

	@Test
	@DisplayName("권한: 팀장은 조회만 (전송·모의 은행·대사 실행 불가)")
	void teamjangCannotRun() throws Exception {
		MockHttpSession m = login("M0001");

		assertThat(errorMsg(call(SEND, p(), m))).contains("권한이 없습니다");
		assertThat(errorMsg(call(MOCK, p(), m))).contains("권한이 없습니다");
		assertThat(errorMsg(call(DAESA, p("DAESA_DT", PAST), m))).contains("권한이 없습니다");
		assertOk(call(SELECT_DAESA, p("DAESA_DT", PAST), m));
	}

	@Test
	@DisplayName("기준일 검증: 없음·잘못된 날짜·미래 날짜")
	void daesaDtValidation() throws Exception {
		MockHttpSession z = login("Z0001");
		String tomorrow = LocalDate.now().plusDays(1).format(DateTimeFormatter.BASIC_ISO_DATE);

		assertThat(errorMsg(call(DAESA, p(), z))).contains("필수입력항목");
		assertThat(errorMsg(call(DAESA, p("DAESA_DT", "20261332"), z))).contains("올바른 날짜가 아닙니다");
		assertThat(errorMsg(call(DAESA, p("DAESA_DT", tomorrow), z))).contains("미래 날짜");
	}

	/* ------------------------------------------------------------------ 배치 */

	@Test
	@DisplayName("배치: 같은 서비스로 전송·모의 은행 처리, 처리자는 BATCH")
	void batchUsesSameService() throws Exception {
		String jigeupNo = approve();

		batch.send();
		batch.mockBank();

		assertThat(jigeup(jigeupNo)).containsEntry("JIGEUP_SANGTAE_CD", "02").containsEntry("UPD_ID", "BATCH");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM JG_EUNHAENG_RSLT_M WHERE JIGEUP_NO = ?", Integer.class, jigeupNo))
				.isEqualTo(1);
	}

	/* ------------------------------------------------------------------ 동시성 */

	@RepeatedTest(value = 10, name = "{displayName} ({currentRepetition}/10)")
	@DisplayName("동시성: 같은 기준일 대사 재실행 6개가 동시에 → 잠금으로 한 줄 처리, 전부 성공, 지급완료·이력은 한 번")
	void concurrentRerun() throws Exception {
		order("JG2026121000001", "SG2026120100001", 500_000);
		order("JG2026121000002", "SG2026120200002", 800_000);
		MockHttpSession z = login("Z0001");
		assertOk(call(DAESA, p("DAESA_DT", PAST), z));                // 1차: 둘 다 결과누락
		bank("B001", "JG2026121000001", 500_000, PAST, "00");          // 결과가 늦게 도착
		bank("B002", "JG2026121000002", 800_000, PAST, "00");

		int n = 6;
		ExecutorService pool = Executors.newFixedThreadPool(n);
		CountDownLatch ready = new CountDownLatch(n);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Integer>> futures = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			futures.add(pool.submit(() -> {
				ready.countDown();
				start.await();
				return errorCode(call(DAESA, p("DAESA_DT", PAST), z));
			}));
		}
		ready.await();
		start.countDown();
		for (Future<Integer> f : futures) {
			assertThat(f.get(30, TimeUnit.SECONDS)).isEqualTo(NxErrorCode.OK);
		}
		pool.shutdown();

		assertThat(daesaCodes(PAST)).containsOnly(Map.entry("JG2026121000001", "01"), Map.entry("JG2026121000002", "01"));
		assertThat(wanryoHistCnt("SG2026120100001")).isEqualTo(1);
		assertThat(wanryoHistCnt("SG2026120200002")).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT SILHAENG_CNT FROM JG_DAESA_M WHERE DAESA_DT = ?", Integer.class, PAST))
				.isEqualTo(n + 1);   // 1차 1회 + 동시 n회
	}
}
