package cg.ins.cmmn;

import java.util.HashMap;
import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * 보험 업무 공통 DAO (상태 이력, 코드 검증)
 */
@Repository("insComDAO")
public class InsComDAO extends EgovAbstractMapper {

	/**
	 * 상태 이력 등록. row에는 SAGO_NO, session, PGM_ID가 있어야 한다.
	 */
	public void insertSangtaeHist(Map<String, Object> row, SagoSangtae before, SagoSangtae after, String sayu) {
		Map<String, Object> p = new HashMap<>();
		p.put("SAGO_NO", row.get("SAGO_NO"));
		p.put("BEFORE_SANGTAE_CD", before == null ? null : before.getCode());
		p.put("AFTER_SANGTAE_CD", after.getCode());
		p.put("SAYU", sayu);
		p.put("session", row.get("session"));
		p.put("PGM_ID", row.get("PGM_ID"));
		insert("InsComMapper.insertSangtaeHist", p);
	}

	/** 보험 계약 (없으면 null) */
	public Map<String, Object> selectGyeyak(String jeunggwonNo) {
		return selectOne("InsComMapper.selectGyeyak", jeunggwonNo);
	}

	public boolean isValidCode(String groupCd, Object comCd) {
		if (comCd == null) {
			return false;
		}
		Map<String, Object> p = new HashMap<>();
		p.put("GROUP_CD", groupCd);
		p.put("COM_CD", String.valueOf(comCd));
		Integer cnt = selectOne("InsComMapper.selectCodeCnt", p);
		return cnt != null && cnt > 0;
	}
}
