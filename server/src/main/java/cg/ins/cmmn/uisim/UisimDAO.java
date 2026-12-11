package cg.ins.cmmn.uisim;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * Gate 1 룰 설정·평가 결과 DAO
 */
@Repository("uisimDAO")
public class UisimDAO extends EgovAbstractMapper {

	/** 사용 중인 룰 설정 */
	public List<UisimRuleConfig> selectRuleList() {
		List<Map<String, Object>> rows = selectList("UisimMapper.selectRuleList");
		List<UisimRuleConfig> list = new ArrayList<>(rows.size());
		for (Map<String, Object> r : rows) {
			list.add(new UisimRuleConfig(
					  (String) r.get("RULE_CD")
					, (String) r.get("RULE_NM")
					, ((Number) r.get("JEOMSU")).intValue()
					, toDecimal(r.get("GIJUN_VAL1"))
					, toDecimal(r.get("GIJUN_VAL2"))));
		}
		return list;
	}

	public int selectClaimCnt(String jeunggwonNo, String fromDt, String toDt) {
		Map<String, Object> p = new HashMap<>();
		p.put("JEUNGGWON_NO", jeunggwonNo);
		p.put("FROM_DT", fromDt);
		p.put("TO_DT", toDt);
		Integer cnt = selectOne("UisimMapper.selectClaimCnt", p);
		return cnt == null ? 0 : cnt;
	}

	public int deleteUisimH(String sagoNo) {
		return delete("UisimMapper.deleteUisimH", sagoNo);
	}

	public int insertUisimH(String sagoNo, UisimHit hit) {
		Map<String, Object> p = new HashMap<>();
		p.put("SAGO_NO", sagoNo);
		p.put("RULE_CD", hit.ruleCd());
		p.put("JEOMSU", hit.jeomsu());
		p.put("GEUNGEO", hit.geungeo());
		return insert("UisimMapper.insertUisimH", p);
	}

	public int updateSagoUisim(String sagoNo, UisimResult result) {
		Map<String, Object> p = new HashMap<>();
		p.put("SAGO_NO", sagoNo);
		p.put("UISIM_JEOMSU", result.totalJeomsu());
		p.put("UISIM_DEUNGGEUP_CD", result.grade().getCode());
		return update("UisimMapper.updateSagoUisim", p);
	}

	private static BigDecimal toDecimal(Object o) {
		return o == null ? null : new BigDecimal(o.toString());
	}
}
