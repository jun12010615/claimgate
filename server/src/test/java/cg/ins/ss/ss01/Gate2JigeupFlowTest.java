package cg.ins.ss.ss01;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxPlatformData;
import cg.test.NxTestSupport;

/**
 * Gate 2 (정확히 한 번 지급) 시나리오 테스트.
 *
 * seed: SG2026120500005 — 결재요청(40), 심사자 A0002(T1팀), 지급예정액 1,800,000원, 의심등급 L, VERSION 0
 */
class Gate2JigeupFlowTest extends NxTestSupport {

	private static final String APPROVE = "/ss01_002_t/saveApprove.do";
	private static final String REJECT  = "/ss01_002_t/saveReject.do";
	private static final String SAGO    = "SG2026120500005";

	private static String approveXml(String sagoNo, String idemKey, int version, String... extra) {
		List<String> kv = new ArrayList<>(List.of(
				"PGM_ID", "ss01_002_t", "SAGO_NO", sagoNo, "IDEM_KEY", idemKey, "VERSION_NO", String.valueOf(version),
				"EUNHAENG_CD", "088", "GYEJWA_NO", "110-123-456789", "YEGEUMJU_NM", "파하가"));
		kv.addAll(List.of(extra));
		return nxParams(kv.toArray(new String[0]));
	}

	private int jigeupCnt(String sagoNo) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM JG_JIGEUP_M WHERE SAGO_NO = ?", Integer.class, sagoNo);
	}

	private String sangtae(String sagoNo) {
		return jdbc.queryForObject("SELECT SANGTAE_CD FROM SG_SAGO_M WHERE SAGO_NO = ?", String.class, sagoNo);
	}

	private static Map<String, Object> result(NxPlatformData pd) {
		return rows(pd, "dsResult").get(0);
	}

	@Test
	@DisplayName("승인(지급): 40→50, 지급 지시 1건, 금액은 클라이언트 값이 아니라 DB 심사 결과, 결재자는 세션 사용자")
	void approve() throws Exception {
		NxPlatformData pd = call(APPROVE, approveXml(SAGO, "KEY-APPROVE-0001", 0, "JIGEUP_AMT", "99999999"), login("M0001"));

		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
		assertThat(result(pd)).containsEntry("REPLAY_YN", "N").containsEntry("AFTER_SANGTAE_CD", "50");
		assertThat(sangtae(SAGO)).isEqualTo("50");

		Map<String, Object> jg = jdbc.queryForMap("SELECT * FROM JG_JIGEUP_M WHERE SAGO_NO = ?", SAGO);
		assertThat((BigDecimal) jg.get("JIGEUP_AMT")).isEqualByComparingTo("1800000");
		assertThat(jg.get("IDEM_KEY")).isEqualTo("KEY-APPROVE-0001");
		assertThat(jg.get("INS_ID")).isEqualTo("M0001");
		assertThat(jdbc.queryForObject("SELECT GYEOLJAE_ID FROM SS_SIMSA_M WHERE SAGO_NO = ?", String.class, SAGO)).isEqualTo("M0001");
	}

	@Test
	@DisplayName("멱등: 같은 요청키로 다시 보내면(재시도·더블클릭) 처음 결과를 그대로 돌려주고 지급은 1건")
	void idempotentReplay() throws Exception {
		MockHttpSession s = login("M0001");
		NxPlatformData first  = call(APPROVE, approveXml(SAGO, "KEY-REPLAY-0001", 0), s);
		NxPlatformData second = call(APPROVE, approveXml(SAGO, "KEY-REPLAY-0001", 0), s);

		assertThat(errorCode(second)).as(errorMsg(second)).isEqualTo(NxErrorCode.OK);
		assertThat(result(second)).containsEntry("REPLAY_YN", "Y")
				.containsEntry("JIGEUP_NO", result(first).get("JIGEUP_NO"));
		assertThat(jigeupCnt(SAGO)).isEqualTo(1);
	}

	@Test
	@DisplayName("다른 요청키로 같은 사고를 다시 승인 → 상태로 거부, 지급은 1건")
	void secondApproveWithOtherKey() throws Exception {
		MockHttpSession s = login("M0001");
		call(APPROVE, approveXml(SAGO, "KEY-OTHER-0001", 0), s);

		NxPlatformData pd = call(APPROVE, approveXml(SAGO, "KEY-OTHER-0002", 1), s);

		assertThat(errorMsg(pd)).contains("결재요청 상태가 아닙니다").contains("지급대기");
		assertThat(jigeupCnt(SAGO)).isEqualTo(1);
	}

	@Test
	@DisplayName("요청키를 다른 사고에 재사용하면 거부")
	void idemKeyReusedForOtherClaim() throws Exception {
		MockHttpSession s = login("M0001");
		call(APPROVE, approveXml(SAGO, "KEY-REUSE-0001", 0), s);

		NxPlatformData pd = call(APPROVE, approveXml("SG2026120400004", "KEY-REUSE-0001", 0), s);

		assertThat(errorMsg(pd)).contains("이미 다른 요청에 사용된 요청키");
	}

	@Test
	@DisplayName("4-eyes: 본인이 심사한 건은 결재 불가")
	void cannotApproveOwnSimsa() throws Exception {
		jdbc.update("UPDATE CM_USER_M SET GWONHAN_CD = '03' WHERE USER_NO = 'A0002'");   // 심사자가 팀장이 된 상황

		NxPlatformData pd = call(APPROVE, approveXml(SAGO, "KEY-4EYES-0001", 0), login("A0002"));

		assertThat(errorMsg(pd)).contains("본인이 심사한 건은 결재할 수 없습니다");
		assertThat(sangtae(SAGO)).isEqualTo("40");
	}

	@Test
	@DisplayName("Gate 1 연결: 고위험 건은 확인 사유 없이 승인 불가, 사유를 넣으면 승인되고 사유가 남는다")
	void highRiskNeedsSayu() throws Exception {
		jdbc.update("UPDATE SG_SAGO_M SET UISIM_DEUNGGEUP_CD = 'H', UISIM_JEOMSU = 70 WHERE SAGO_NO = ?", SAGO);
		MockHttpSession s = login("M0001");

		NxPlatformData noSayu = call(APPROVE, approveXml(SAGO, "KEY-HIGH-0001", 0), s);
		assertThat(errorMsg(noSayu)).contains("고위험 건은 확인 사유를 입력해야");
		assertThat(jigeupCnt(SAGO)).isZero();

		NxPlatformData withSayu = call(APPROVE, approveXml(SAGO, "KEY-HIGH-0002", 0,
				"UISIM_HWAGIN_SAYU", "현장 조사로 누수 원인 확인, 계약 전 기왕증 없음"), s);
		assertThat(errorCode(withSayu)).as(errorMsg(withSayu)).isEqualTo(NxErrorCode.OK);
		assertThat(jdbc.queryForObject("SELECT UISIM_HWAGIN_SAYU FROM SS_SIMSA_M WHERE SAGO_NO = ?", String.class, SAGO))
				.startsWith("현장 조사로");
	}

	@Test
	@DisplayName("팀 범위: 다른 팀 사정사가 심사한 건은 '대상 없음'과 같은 메시지")
	void otherTeam() throws Exception {
		jdbc.update("UPDATE SS_SIMSA_M SET SIMSA_ID = 'A0003' WHERE SAGO_NO = ?", SAGO);   // T2팀

		NxPlatformData pd = call(APPROVE, approveXml(SAGO, "KEY-TEAM-0001", 0), login("M0001"));

		assertThat(errorMsg(pd)).isEqualTo("[" + SAGO + "] 대상이 없거나 권한이 없습니다.");
	}

	@Test
	@DisplayName("부지급 결과면 80(부지급종결), 지급 지시 없음")
	void bujigeup() throws Exception {
		jdbc.update("UPDATE SS_SIMSA_M SET SIMSA_GYEOLGWA_CD = '02' WHERE SAGO_NO = ?", SAGO);

		NxPlatformData pd = call(APPROVE, nxParams("PGM_ID", "ss01_002_t", "SAGO_NO", SAGO,
				"IDEM_KEY", "KEY-BUJI-0001", "VERSION_NO", "0"), login("M0001"));

		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
		assertThat(sangtae(SAGO)).isEqualTo("80");
		assertThat(jigeupCnt(SAGO)).isZero();
	}

	@Test
	@DisplayName("지급 계좌 검증: 은행 코드, 계좌 형식")
	void accountValidation() throws Exception {
		MockHttpSession s = login("M0001");

		assertThat(errorMsg(call(APPROVE, approveXml(SAGO, "KEY-ACC-0001", 0, "EUNHAENG_CD", "999"), s)))
				.contains("지급 은행 코드가 올바르지 않습니다");
		assertThat(errorMsg(call(APPROVE, approveXml(SAGO, "KEY-ACC-0002", 0, "GYEJWA_NO", "110-abc"), s)))
				.contains("계좌번호는 숫자와");
		assertThat(sangtae(SAGO)).isEqualTo("40");
	}

	@Test
	@DisplayName("반려: 40→30, 사유 필수, 이력에 사유")
	void reject() throws Exception {
		MockHttpSession s = login("M0001");

		assertThat(errorMsg(call(REJECT, nxParams("PGM_ID", "ss01_002_t", "SAGO_NO", SAGO, "VERSION_NO", "0"), s)))
				.contains("반려 사유 은(는) 필수입력항목입니다");

		NxPlatformData pd = call(REJECT, nxParams("PGM_ID", "ss01_002_t", "SAGO_NO", SAGO, "VERSION_NO", "0",
				"SAYU", "도배 범위 재산정 필요"), s);
		assertThat(errorCode(pd)).as(errorMsg(pd)).isEqualTo(NxErrorCode.OK);
		assertThat(sangtae(SAGO)).isEqualTo("30");
		assertThat(jdbc.queryForObject("SELECT SAYU FROM SS_SANGTAE_H WHERE SAGO_NO = ? AND AFTER_SANGTAE_CD = '30' AND BEFORE_SANGTAE_CD = '40'",
				String.class, SAGO)).isEqualTo("반려: 도배 범위 재산정 필요");
	}

	@Test
	@DisplayName("접수담당은 결재 화면 API 자체를 호출할 수 없다 (메뉴 권한 인터셉터)")
	void jeopsuCannotCall() throws Exception {
		NxPlatformData pd = call(APPROVE, approveXml(SAGO, "KEY-AUTH-0001", 0), login("R0001"));

		assertThat(errorMsg(pd)).isEqualTo("해당 화면을 사용할 권한이 없습니다.");
	}

	/* ------------------------------------------------------------------ 동시성 */

	/** 같은 시점에 출발하는 요청 N개 */
	private List<NxPlatformData> concurrently(int n, java.util.function.IntFunction<Callable<NxPlatformData>> task) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(n);
		CountDownLatch ready = new CountDownLatch(n);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<NxPlatformData>> futures = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			Callable<NxPlatformData> c = task.apply(i);
			futures.add(pool.submit(() -> {
				ready.countDown();
				start.await();
				return c.call();
			}));
		}
		ready.await();
		start.countDown();
		List<NxPlatformData> results = new ArrayList<>();
		for (Future<NxPlatformData> f : futures) {
			results.add(f.get(30, TimeUnit.SECONDS));
		}
		pool.shutdown();
		return results;
	}

	@RepeatedTest(value = 10, name = "{displayName} ({currentRepetition}/10)")
	@DisplayName("동시성: 팀장 두 명이 서로 다른 요청키로 10번 동시에 승인 → 성공 1, 지급 1건")
	void concurrentApproveDifferentKeys() throws Exception {
		MockHttpSession m1 = login("M0001");
		MockHttpSession m2 = login("M0002");

		List<NxPlatformData> results = concurrently(10, i -> () ->
				call(APPROVE, approveXml(SAGO, "KEY-RACE-" + String.format("%04d", i), 0), i % 2 == 0 ? m1 : m2));

		long ok = results.stream().filter(r -> errorCode(r) == NxErrorCode.OK).count();
		assertThat(ok).as("성공은 정확히 1건").isEqualTo(1);
		assertThat(results).filteredOn(r -> errorCode(r) != NxErrorCode.OK)
				.allSatisfy(r -> assertThat(errorCode(r)).as(errorMsg(r)).isEqualTo(NxErrorCode.BIZ_ERROR));
		assertThat(jigeupCnt(SAGO)).isEqualTo(1);
		assertThat(sangtae(SAGO)).isEqualTo("50");
	}

	@RepeatedTest(value = 10, name = "{displayName} ({currentRepetition}/10)")
	@DisplayName("동시성: 같은 요청키로 10번 동시 재시도 → 지급 1건, 10개 응답 모두 성공이고 같은 지급번호")
	void concurrentRetrySameKey() throws Exception {
		MockHttpSession m1 = login("M0001");

		List<NxPlatformData> results = concurrently(10, i -> () -> call(APPROVE, approveXml(SAGO, "KEY-RETRY-STORM", 0), m1));

		assertThat(results).allSatisfy(r -> assertThat(errorCode(r)).as(errorMsg(r)).isEqualTo(NxErrorCode.OK));
		assertThat(results).extracting(r -> result(r).get("JIGEUP_NO")).containsOnly(result(results.get(0)).get("JIGEUP_NO"));
		assertThat(results).extracting(r -> result(r).get("REPLAY_YN")).containsOnlyOnce("N");
		assertThat(jigeupCnt(SAGO)).isEqualTo(1);
	}
}
