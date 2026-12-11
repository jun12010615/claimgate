package cg.ins.cmmn.uisim.rule;

import java.util.Optional;

import org.springframework.stereotype.Component;

import cg.ins.cmmn.uisim.UisimContext;
import cg.ins.cmmn.uisim.UisimHit;
import cg.ins.cmmn.uisim.UisimRule;
import cg.ins.cmmn.uisim.UisimRuleConfig;

/**
 * R02 반복 청구: 사고일 기준 최근 GIJUN_VAL1(일) 동안 같은 증권의 청구가 GIJUN_VAL2(건) 이상 (이번 건 포함)
 */
@Component
public class R02BanbokCheongguRule implements UisimRule {

	@Override
	public String ruleCd() {
		return "R02";
	}

	@Override
	public Optional<UisimHit> evaluate(UisimContext ctx, UisimRuleConfig config) {
		int days  = config.requireVal1().intValue();
		int limit = config.requireVal2().intValue();

		int cnt = ctx.history().countSince(ctx.sagoDt().minusDays(days));
		if (cnt < limit) {
			return Optional.empty();
		}
		return Optional.of(new UisimHit(ruleCd(), config.jeomsu(),
				"최근 " + days + "일간 동일 증권 청구 " + cnt + "건 (기준 " + limit + "건 이상)"));
	}
}
