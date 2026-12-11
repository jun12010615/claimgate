package cg.ins.cmmn.uisim;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * <pre>
 * @title   Gate 1 사기 의심 룰 엔진
 * @desc    사고 접수·접수내용 수정 시 호출. 룰 실행 → 점수 합 → 등급 → 근거와 함께 저장.
 *          호출한 서비스의 트랜잭션 안에서 실행된다 (접수 저장이 롤백되면 평가 결과도 같이 롤백).
 * </pre>
 *
 * 왜 자동 거절하지 않나
 * <ul>
 *   <li>룰은 오탐이 있다 (예: 계약 직후 진짜 사고)</li>
 *   <li>지급 여부 판단은 손해사정사의 업무 → 시스템은 근거를 보여주고, 고위험 건은 결재 시 확인 사유를 강제한다</li>
 * </ul>
 */
@Component("uisimEngine")
public class UisimEngine {

	private static final Logger LOGGER = LoggerFactory.getLogger(UisimEngine.class);
	private static final DateTimeFormatter YMD = DateTimeFormatter.ofPattern("yyyyMMdd");

	private final Map<String, UisimRule> rules = new HashMap<>();
	private final UisimDAO uisimDAO;

	@Autowired
	public UisimEngine(List<UisimRule> ruleBeans, UisimDAO uisimDAO) {
		for (UisimRule r : ruleBeans) {
			if (rules.put(r.ruleCd(), r) != null) {
				throw new IllegalStateException("의심 룰 코드 중복: " + r.ruleCd());
			}
		}
		this.uisimDAO = uisimDAO;
	}

	/**
	 * 순수 평가 (DB 저장 없음). 설정(사용 중인 룰)마다 구현체를 찾아 실행한다.
	 */
	public UisimResult evaluate(UisimContext ctx, List<UisimRuleConfig> configs) {
		List<UisimHit> hits = new ArrayList<>();
		for (UisimRuleConfig cfg : configs) {
			UisimRule rule = rules.get(cfg.ruleCd());
			if (rule == null) {
				LOGGER.warn("의심 룰 설정은 있는데 구현체가 없음: {}", cfg.ruleCd());
				continue;
			}
			rule.evaluate(ctx, cfg).ifPresent(hits::add);
		}
		return UisimResult.of(hits);
	}

	/**
	 * 평가 후 저장: 기존 결과 삭제 → 해당 룰 등록 → 사고 테이블에 점수·등급 반영.
	 *
	 * @param row    SAGO_NO, JEUNGGWON_NO, SAGO_DT, CHEONGGU_AMT (+ session, PGM_ID)
	 * @param gyeyak GYEYAK_DT, BOJANG_HANDO_AMT
	 */
	public UisimResult evaluateAndSave(Map<String, Object> row, Map<String, Object> gyeyak) {
		String sagoNo      = (String) row.get("SAGO_NO");
		String jeunggwonNo = (String) row.get("JEUNGGWON_NO");
		LocalDate sagoDt   = LocalDate.parse(String.valueOf(row.get("SAGO_DT")), YMD);

		UisimContext ctx = new UisimContext(
				  sagoNo
				, sagoDt
				, toDecimal(row.get("CHEONGGU_AMT"))
				, LocalDate.parse(String.valueOf(gyeyak.get("GYEYAK_DT")), YMD)
				, toDecimal(gyeyak.get("BOJANG_HANDO_AMT"))
				, from -> uisimDAO.selectClaimCnt(jeunggwonNo, from.format(YMD), sagoDt.format(YMD)));

		UisimResult result = evaluate(ctx, uisimDAO.selectRuleList());

		uisimDAO.deleteUisimH(sagoNo);
		for (UisimHit hit : result.hits()) {
			uisimDAO.insertUisimH(sagoNo, hit);
		}
		uisimDAO.updateSagoUisim(sagoNo, result);
		return result;
	}

	private static BigDecimal toDecimal(Object o) {
		return o == null ? null : new BigDecimal(o.toString());
	}
}
