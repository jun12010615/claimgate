package cg.cmmn.log.service.impl;

import java.util.HashMap;
import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * 접속기록 / 로그인 이력 DAO (INSERT·SELECT만)
 */
@Repository("jeopsokLogDAO")
public class JeopsokLogDAO extends EgovAbstractMapper {

	public int insertJeopsokLog(Map<String, Object> map) {
		return insert("JeopsokLogMapper.insertJeopsokLog", map);
	}

	public int insertLoginHist(Map<String, Object> map) {
		return insert("JeopsokLogMapper.insertLoginHist", map);
	}

	public Map<String, Object> selectLastLogin(String userNo) {
		Map<String, Object> p = new HashMap<>();
		p.put("USER_NO", userNo);
		return selectOne("JeopsokLogMapper.selectLastLogin", p);
	}
}
