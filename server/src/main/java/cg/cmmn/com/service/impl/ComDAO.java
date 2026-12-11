package cg.cmmn.com.service.impl;

import java.util.List;
import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * 공통 조회 DAO
 */
@Repository("comDAO")
public class ComDAO extends EgovAbstractMapper {

	public List<Map<String, Object>> selectComCode(Map<String, Object> map) {
		return selectList("ComMapper.selectComCode", map);
	}

	/** SQL_ID는 ComServiceImpl.checkSqlId 를 통과한 값만 들어온다 */
	public List<Map<String, Object>> selectList(String sqlId, Map<String, Object> map) {
		return super.selectList(sqlId, map);
	}
}
