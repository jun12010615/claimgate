package cg.ins.cmmn.uisim;

import java.util.Optional;

/**
 * <pre>
 * @title   Gate 1 사기 의심 룰
 * @desc    룰 하나 = 구현체 하나. 새 룰은 이 인터페이스를 구현하고 SG_UISIM_RULE_C에 행을 추가하면 된다.
 * </pre>
 *
 * 구현 규칙
 * <ul>
 *   <li>임계값·점수는 하드코딩하지 않고 {@link UisimRuleConfig}에서 받는다 (운영자가 테이블에서 조정)</li>
 *   <li>DB를 직접 조회하지 않는다. 필요한 값은 {@link UisimContext}로 받는다 → 단위 테스트가 쉬움</li>
 *   <li>해당하면 근거 문장을 돌려준다. 심사자가 "왜 의심인지"를 바로 읽을 수 있어야 함</li>
 * </ul>
 */
public interface UisimRule {

	/** SG_UISIM_RULE_C.RULE_CD 와 같은 값 */
	String ruleCd();

	/** 해당하면 점수·근거, 아니면 empty */
	Optional<UisimHit> evaluate(UisimContext ctx, UisimRuleConfig config);
}
