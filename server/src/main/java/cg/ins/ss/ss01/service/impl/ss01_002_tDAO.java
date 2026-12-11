package cg.ins.ss.ss01.service.impl;

import java.util.List;
import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * 심사 결재 DAO
 */
@Repository("ss01_002_tDAO")
public class ss01_002_tDAO extends EgovAbstractMapper {

	public List<Map<String, Object>> selectMain(Map<String, Object> map) {
		return selectList("ss01_002_tMapper.selectMain", map);
	}

	/** 사고 행 잠금 (트랜잭션 끝까지 유지). 없으면 null */
	public String selectSagoForUpdate(Map<String, Object> map) {
		return selectOne("ss01_002_tMapper.selectSagoForUpdate", map);
	}

	public Map<String, Object> selectSagoSimsa(Map<String, Object> map) {
		return selectOne("ss01_002_tMapper.selectSagoSimsa", map);
	}

	public int updateSangtae(Map<String, Object> map) {
		return update("ss01_002_tMapper.updateSangtae", map);
	}

	public int updateGyeoljae(Map<String, Object> map) {
		return update("ss01_002_tMapper.updateGyeoljae", map);
	}
}
