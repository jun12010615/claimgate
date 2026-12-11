package cg.cmmn.cm.cm01.service.impl;

import java.util.List;
import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * 접속기록 조회 DAO
 */
@Repository("cm01_002_tDAO")
public class cm01_002_tDAO extends EgovAbstractMapper {

	public List<Map<String, Object>> selectLogin(Map<String, Object> map) {
		return selectList("cm01_002_tMapper.selectLogin", map);
	}

	public List<Map<String, Object>> selectJeopsok(Map<String, Object> map) {
		return selectList("cm01_002_tMapper.selectJeopsok", map);
	}

	public List<Map<String, Object>> selectPgmCbo(Map<String, Object> map) {
		return selectList("cm01_002_tMapper.selectPgmCbo", map);
	}
}
