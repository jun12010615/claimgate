package cg.ins.cmmn.uisim;

import java.math.BigDecimal;

/**
 * 룰 설정 (SG_UISIM_RULE_C 한 행).
 *
 * @param ruleCd    룰 코드
 * @param ruleNm    룰명
 * @param jeomsu    해당 시 점수
 * @param gijunVal1 임계값 1 (룰마다 의미가 다름)
 * @param gijunVal2 임계값 2
 */
public record UisimRuleConfig(String ruleCd, String ruleNm, int jeomsu, BigDecimal gijunVal1, BigDecimal gijunVal2) {

	/** 임계값이 비어 있으면 설정 오류 → 조용히 넘어가지 않고 예외 (룰이 꺼진 걸 아무도 모르는 상황 방지) */
	public BigDecimal requireVal1() {
		if (gijunVal1 == null) {
			throw new IllegalStateException("의심 룰 " + ruleCd + "의 GIJUN_VAL1이 설정되지 않았습니다.");
		}
		return gijunVal1;
	}

	public BigDecimal requireVal2() {
		if (gijunVal2 == null) {
			throw new IllegalStateException("의심 룰 " + ruleCd + "의 GIJUN_VAL2가 설정되지 않았습니다.");
		}
		return gijunVal2;
	}
}
