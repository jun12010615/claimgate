package cg.ins.cmmn.uisim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import cg.ins.cmmn.uisim.rule.R01GyeyakJikhuRule;
import cg.ins.cmmn.uisim.rule.R02BanbokCheongguRule;
import cg.ins.cmmn.uisim.rule.R03GoaekCheongguRule;

/**
 * 룰 단위 테스트: DB·Spring 없이 경계값 위주로 검증.
 */
class UisimRuleTest {

	private static final LocalDate GYEYAK = LocalDate.of(2026, 11, 1);

	private static final UisimRuleConfig R01 = new UisimRuleConfig("R01", "계약 직후 사고", 40, bd(30), null);
	private static final UisimRuleConfig R02 = new UisimRuleConfig("R02", "반복 청구", 30, bd(365), bd(3));
	private static final UisimRuleConfig R03 = new UisimRuleConfig("R03", "고액 청구", 30, bd(80), null);

	private static BigDecimal bd(long v) {
		return BigDecimal.valueOf(v);
	}

	/** 사고일, 청구금액, 보장한도, 청구건수 */
	private static UisimContext ctx(LocalDate sagoDt, long amt, long hando, int claimCnt) {
		return new UisimContext("SG-TEST", sagoDt, bd(amt), GYEYAK, bd(hando), from -> claimCnt);
	}

	@Nested
	@DisplayName("R01 계약 직후 사고")
	class R01Test {

		private final UisimRule rule = new R01GyeyakJikhuRule();

		@ParameterizedTest(name = "계약 후 {0}일 → 해당 {1}")
		@CsvSource({ "0, true", "30, true", "31, false", "365, false" })
		void boundary(int days, boolean hit) {
			assertThat(rule.evaluate(ctx(GYEYAK.plusDays(days), 1, 100, 1), R01).isPresent()).isEqualTo(hit);
		}

		@Test
		@DisplayName("근거 문장에 경과일과 기준이 들어간다")
		void geungeo() {
			UisimHit hit = rule.evaluate(ctx(GYEYAK.plusDays(12), 1, 100, 1), R01).orElseThrow();

			assertThat(hit.jeomsu()).isEqualTo(40);
			assertThat(hit.geungeo()).isEqualTo("계약 후 12일 만에 발생한 사고 (기준 30일 이내)");
		}

		@Test
		@DisplayName("임계값을 바꾸면 결과가 바뀐다 (운영자가 테이블에서 조정)")
		void configurable() {
			UisimRuleConfig strict = new UisimRuleConfig("R01", "계약 직후 사고", 40, bd(10), null);

			assertThat(rule.evaluate(ctx(GYEYAK.plusDays(12), 1, 100, 1), strict)).isEmpty();
		}
	}

	@Nested
	@DisplayName("R02 반복 청구")
	class R02Test {

		private final UisimRule rule = new R02BanbokCheongguRule();

		@ParameterizedTest(name = "청구 {0}건 → 해당 {1}")
		@CsvSource({ "1, false", "2, false", "3, true", "7, true" })
		void boundary(int cnt, boolean hit) {
			assertThat(rule.evaluate(ctx(LocalDate.of(2026, 12, 1), 1, 100, cnt), R02).isPresent()).isEqualTo(hit);
		}

		@Test
		@DisplayName("조회 시작일 = 사고일 - 기준일수")
		void lookbackFrom() {
			LocalDate sagoDt = LocalDate.of(2026, 12, 1);
			LocalDate[] asked = new LocalDate[1];
			UisimContext c = new UisimContext("SG-TEST", sagoDt, bd(1), GYEYAK, bd(100), from -> {
				asked[0] = from;
				return 4;
			});

			UisimHit hit = rule.evaluate(c, R02).orElseThrow();

			assertThat(asked[0]).isEqualTo(sagoDt.minusDays(365));
			assertThat(hit.geungeo()).isEqualTo("최근 365일간 동일 증권 청구 4건 (기준 3건 이상)");
		}
	}

	@Nested
	@DisplayName("R03 고액 청구")
	class R03Test {

		private final UisimRule rule = new R03GoaekCheongguRule();

		@ParameterizedTest(name = "한도 10,000,000원 중 {0}원 → 해당 {1}")
		@CsvSource({ "7999999, false", "8000000, true", "10000000, true" })
		void boundary(long amt, boolean hit) {
			assertThat(rule.evaluate(ctx(LocalDate.of(2026, 12, 1), amt, 10_000_000, 1), R03).isPresent()).isEqualTo(hit);
		}

		@Test
		@DisplayName("나눗셈 없이 비교 → 한도가 나누어떨어지지 않아도 경계가 정확 (한도 3원, 80% = 2.4원)")
		void noRoundingAtBoundary() {
			assertThat(rule.evaluate(ctx(LocalDate.of(2026, 12, 1), 2, 3, 1), R03)).as("2원 = 66%").isEmpty();
			assertThat(rule.evaluate(ctx(LocalDate.of(2026, 12, 1), 3, 3, 1), R03)).as("3원 = 100%").isPresent();
		}

		@Test
		@DisplayName("근거 문장: 금액은 천 단위 콤마, 비율은 내림")
		void geungeo() {
			UisimHit hit = rule.evaluate(ctx(LocalDate.of(2026, 12, 1), 8_700_000, 10_000_000, 1), R03).orElseThrow();

			assertThat(hit.geungeo()).isEqualTo("보장한도 10,000,000원 중 8,700,000원(87%) 청구 (기준 80% 이상)");
		}
	}

	@Nested
	@DisplayName("엔진: 점수 합산과 등급")
	class EngineTest {

		private final UisimEngine engine = new UisimEngine(
				List.of(new R01GyeyakJikhuRule(), new R02BanbokCheongguRule(), new R03GoaekCheongguRule()), null);

		@ParameterizedTest(name = "{0}점 → {1}")
		@CsvSource({ "0, L", "39, L", "40, M", "69, M", "70, H", "100, H" })
		void grade(int jeomsu, String grade) {
			assertThat(UisimGrade.of(jeomsu).getCode()).isEqualTo(grade);
		}

		@Test
		@DisplayName("R01(40) + R03(30) = 70 → 고위험")
		void sumToHigh() {
			UisimResult r = engine.evaluate(ctx(GYEYAK.plusDays(10), 9_000_000, 10_000_000, 1), List.of(R01, R02, R03));

			assertThat(r.totalJeomsu()).isEqualTo(70);
			assertThat(r.grade()).isEqualTo(UisimGrade.H);
			assertThat(r.hits()).extracting(UisimHit::ruleCd).containsExactly("R01", "R03");
		}

		@Test
		@DisplayName("세 룰 모두 해당해도 100점 상한")
		void capAt100() {
			UisimRuleConfig r01Big = new UisimRuleConfig("R01", "x", 90, bd(30), null);
			UisimResult r = engine.evaluate(ctx(GYEYAK.plusDays(1), 10_000_000, 10_000_000, 5), List.of(r01Big, R02, R03));

			assertThat(r.totalJeomsu()).isEqualTo(100);
		}

		@Test
		@DisplayName("사용 안 함(설정에서 빠진) 룰은 실행하지 않는다")
		void onlyConfiguredRules() {
			UisimResult r = engine.evaluate(ctx(GYEYAK.plusDays(1), 10_000_000, 10_000_000, 5), List.of(R03));

			assertThat(r.hits()).extracting(UisimHit::ruleCd).containsExactly("R03");
		}

		@Test
		@DisplayName("임계값이 비어 있으면 조용히 넘어가지 않고 예외 (룰이 꺼진 걸 모르는 상황 방지)")
		void missingThreshold() {
			UisimRuleConfig broken = new UisimRuleConfig("R01", "x", 40, null, null);

			assertThatThrownBy(() -> engine.evaluate(ctx(GYEYAK, 1, 100, 1), List.of(broken)))
					.isInstanceOf(IllegalStateException.class)
					.hasMessageContaining("GIJUN_VAL1");
		}

		@Test
		@DisplayName("같은 룰 코드 구현체가 두 개면 시작 시점에 실패")
		void duplicateRuleCd() {
			assertThatThrownBy(() -> new UisimEngine(List.of(new R01GyeyakJikhuRule(), new R01GyeyakJikhuRule()), null))
					.isInstanceOf(IllegalStateException.class);
		}
	}
}
