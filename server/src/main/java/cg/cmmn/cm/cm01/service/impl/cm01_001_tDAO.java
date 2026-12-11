package cg.cmmn.cm.cm01.service.impl;

import java.util.List;
import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * 사용자 관리 DAO
 */
@Repository("cm01_001_tDAO")
public class cm01_001_tDAO extends EgovAbstractMapper {

	public List<Map<String, Object>> selectMain(Map<String, Object> map) {
		return selectList("cm01_001_tMapper.selectMain", map);
	}

	public Map<String, Object> selectUser(Map<String, Object> map) {
		return selectOne("cm01_001_tMapper.selectUser", map);
	}

	public boolean isValidCode(String groupCd, Object comCd) {
		Map<String, Object> p = new java.util.HashMap<>();
		p.put("GROUP_CD", groupCd);
		p.put("COM_CD", comCd);
		Integer cnt = selectOne("cm01_001_tMapper.selectCodeCnt", p);
		return cnt != null && cnt > 0;
	}

	public int selectJinhaengCnt(Map<String, Object> map) {
		Integer cnt = selectOne("cm01_001_tMapper.selectJinhaengCnt", map);
		return cnt == null ? 0 : cnt;
	}

	public int insertUser(Map<String, Object> map) {
		return insert("cm01_001_tMapper.insertUser", map);
	}

	public int updateUser(Map<String, Object> map) {
		return update("cm01_001_tMapper.updateUser", map);
	}

	public int updateResetPassword(Map<String, Object> map) {
		return update("cm01_001_tMapper.updateResetPassword", map);
	}

	public int updateUnlock(Map<String, Object> map) {
		return update("cm01_001_tMapper.updateUnlock", map);
	}
}
