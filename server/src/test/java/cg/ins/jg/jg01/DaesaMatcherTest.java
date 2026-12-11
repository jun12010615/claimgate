package cg.ins.jg.jg01;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import cg.ins.jg.jg01.service.DaesaMatcher;
import cg.ins.jg.jg01.service.DaesaMatcher.BankResult;
import cg.ins.jg.jg01.service.DaesaMatcher.Order;
import cg.ins.jg.jg01.service.DaesaMatcher.Result;

/**
 * 대사 판정 단위 테스트 (DB 없이)
 */
class DaesaMatcherTest {

	private static Order order(String no, long amt) {
		return new Order(no, BigDecimal.valueOf(amt));
	}

	private static BankResult ok(String no, long amt) {
		return new BankResult(no, BigDecimal.valueOf(amt), "00");
	}

	private static BankResult fail(String no, long amt) {
		return new BankResult(no, BigDecimal.valueOf(amt), "51");
	}

	private static Result only(List<Order> orders, List<BankResult> bank) {
		List<Result> rs = DaesaMatcher.match(orders, bank);
		assertThat(rs).hasSize(1);
		return rs.get(0);
	}

	@Test
	@DisplayName("일치: 성공 1건, 금액 같음 (1000 == 1000.00 도 같다)")
	void ilchi() {
		Result r = only(List.of(order("J1", 1000)), List.of(new BankResult("J1", new BigDecimal("1000.00"), "00")));

		assertThat(r.code()).isEqualTo(DaesaMatcher.ILCHI);
		assertThat(r.isIlchi()).isTrue();
		assertThat(r.georaeCnt()).isEqualTo(1);
	}

	@Test
	@DisplayName("금액불일치: 성공 1건, 금액 다름")
	void geumaek() {
		Result r = only(List.of(order("J1", 1000)), List.of(ok("J1", 1100)));

		assertThat(r.code()).isEqualTo(DaesaMatcher.GEUMAEK);
		assertThat(r.jisiAmt()).isEqualByComparingTo("1000");
		assertThat(r.cheoriAmt()).isEqualByComparingTo("1100");
	}

	@Test
	@DisplayName("은행결과누락: 지시만 있고 결과 없음")
	void rsltNurak() {
		Result r = only(List.of(order("J1", 1000)), List.of());

		assertThat(r.code()).isEqualTo(DaesaMatcher.RSLT_NURAK);
		assertThat(r.cheoriAmt()).isNull();
		assertThat(r.georaeCnt()).isZero();
	}

	@Test
	@DisplayName("지급지시누락: 지시 없는 지급번호로 은행 결과가 옴 (우리가 모르는 돈이 나감)")
	void jisiNurak() {
		Result r = only(List.of(), List.of(ok("UNKNOWN", 500)));

		assertThat(r.code()).isEqualTo(DaesaMatcher.JISI_NURAK);
		assertThat(r.jisiAmt()).isNull();
		assertThat(r.cheoriAmt()).isEqualByComparingTo("500");
	}

	@Test
	@DisplayName("은행처리실패: 결과는 있지만 전부 실패")
	void silpae() {
		Result r = only(List.of(order("J1", 1000)), List.of(fail("J1", 1000)));

		assertThat(r.code()).isEqualTo(DaesaMatcher.CHEORI_SILPAE);
		assertThat(r.cheoriAmt()).isNull();
	}

	@Test
	@DisplayName("은행중복처리: 성공 2건 → 두 번 나감, 처리 금액은 합계")
	void jungbok() {
		Result r = only(List.of(order("J1", 1000)), List.of(ok("J1", 1000), ok("J1", 1000)));

		assertThat(r.code()).isEqualTo(DaesaMatcher.JUNGBOK);
		assertThat(r.cheoriAmt()).isEqualByComparingTo("2000");
		assertThat(r.georaeCnt()).isEqualTo(2);
	}

	@Test
	@DisplayName("은행 재시도 (실패 1 + 성공 1)는 중복이 아니라 일치")
	void retryAfterFailIsIlchi() {
		Result r = only(List.of(order("J1", 1000)), List.of(fail("J1", 1000), ok("J1", 1000)));

		assertThat(r.code()).isEqualTo(DaesaMatcher.ILCHI);
		assertThat(r.georaeCnt()).isEqualTo(2);
	}

	@Test
	@DisplayName("여러 건: 지시 순서대로, 지시 없는 결과는 뒤에")
	void mixed() {
		List<Result> rs = DaesaMatcher.match(
				List.of(order("J1", 1000), order("J2", 2000), order("J3", 3000)),
				List.of(ok("J9", 900), ok("J2", 2000), ok("J1", 1000)));

		assertThat(rs).extracting(Result::jigeupNo).containsExactly("J1", "J2", "J3", "J9");
		assertThat(rs).extracting(Result::code).containsExactly(
				DaesaMatcher.ILCHI, DaesaMatcher.ILCHI, DaesaMatcher.RSLT_NURAK, DaesaMatcher.JISI_NURAK);
	}
}
