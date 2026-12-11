package cg.ins.cmmn.uisim.rule;

import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.springframework.stereotype.Component;

import cg.ins.cmmn.uisim.UisimContext;
import cg.ins.cmmn.uisim.UisimHit;
import cg.ins.cmmn.uisim.UisimRule;
import cg.ins.cmmn.uisim.UisimRuleConfig;

/**
 * R01 계약 직후 사고: 사고일 - 계약일 ≤ GIJUN_VAL1(일)
 * <p>
 * 보험 가입 직후 사고는 "사고를 예정하고 가입"한 경우가 있어 대표적인 조사 대상이다.
 */
@Component
public class R01GyeyakJikhuRule implements UisimRule {

	@Override
	public String ruleCd() {
		return "R01";
	}

	@Override
	public Optional<UisimHit> evaluate(UisimContext ctx, UisimRuleConfig config) {
		long days = ChronoUnit.DAYS.between(ctx.gyeyakDt(), ctx.sagoDt());
		long limit = config.requireVal1().longValue();

		if (days < 0 || days > limit) {
			return Optional.empty();
		}
		return Optional.of(new UisimHit(ruleCd(), config.jeomsu(),
				"계약 후 " + days + "일 만에 발생한 사고 (기준 " + limit + "일 이내)"));
	}
}
