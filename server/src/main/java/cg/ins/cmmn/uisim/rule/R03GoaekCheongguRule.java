package cg.ins.cmmn.uisim.rule;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.Optional;

import org.springframework.stereotype.Component;

import cg.ins.cmmn.uisim.UisimContext;
import cg.ins.cmmn.uisim.UisimHit;
import cg.ins.cmmn.uisim.UisimRule;
import cg.ins.cmmn.uisim.UisimRuleConfig;

/**
 * R03 고액 청구: 청구금액 ≥ 보장한도 × GIJUN_VAL1(%)
 * <p>
 * 비율 비교는 나눗셈 없이 {@code 청구금액 × 100 ≥ 보장한도 × 기준%}로 한다 → 반올림 오차로 경계값이 흔들리지 않음.
 */
@Component
public class R03GoaekCheongguRule implements UisimRule {

	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

	@Override
	public String ruleCd() {
		return "R03";
	}

	@Override
	public Optional<UisimHit> evaluate(UisimContext ctx, UisimRuleConfig config) {
		BigDecimal amt   = ctx.cheongguAmt();
		BigDecimal hando = ctx.bojangHandoAmt();
		BigDecimal pct   = config.requireVal1();

		if (amt == null || hando == null || hando.signum() <= 0) {
			return Optional.empty();
		}
		if (amt.multiply(HUNDRED).compareTo(hando.multiply(pct)) < 0) {
			return Optional.empty();
		}

		BigDecimal ratio = amt.multiply(HUNDRED).divide(hando, 0, RoundingMode.DOWN);   // 표시용 (내림)
		DecimalFormat won = new DecimalFormat("#,##0");
		return Optional.of(new UisimHit(ruleCd(), config.jeomsu(),
				"보장한도 " + won.format(hando) + "원 중 " + won.format(amt) + "원(" + ratio + "%) 청구 (기준 "
						+ pct.stripTrailingZeros().toPlainString() + "% 이상)"));
	}
}
