package cg.ins.ss.ss01.service.impl;

import java.util.List;
import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * 심사 등록 DAO
 */
@Repository("ss01_001_tDAO")
public class ss01_001_tDAO extends EgovAbstractMapper {

	public List<Map<String, Object>> selectMain(Map<String, Object> map) {
		return selectList("ss01_001_tMapper.selectMain", map);
	}

	/** 저장 전 현재값 (사고 + 계약 보장한도). 없으면 null */
	public Map<String, Object> selectSago(Map<String, Object> map) {
		return selectOne("ss01_001_tMapper.selectSago", map);
	}

	/** 기대 상태 + 버전 + 담당자일 때만 1건 (상태가 같으면 버전만 올림) */
	public int updateSangtae(Map<String, Object> map) {
		return update("ss01_001_tMapper.updateSangtae", map);
	}

	public int updateSimsa(Map<String, Object> map) {
		return update("ss01_001_tMapper.updateSimsa", map);
	}

	public int insertSimsa(Map<String, Object> map) {
		return insert("ss01_001_tMapper.insertSimsa", map);
	}
}
