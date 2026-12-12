package cg.ins.ss.ss01.service.impl;

import java.util.List;
import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * AI 품질 현황 DAO
 */
@Repository("ss01_003_tDAO")
public class ss01_003_tDAO extends EgovAbstractMapper {

	public List<Map<String, Object>> selectMain(Map<String, Object> map) {
		return selectList("ss01_003_tMapper.selectMain", map);
	}

	public List<Map<String, Object>> selectPyeongga(Map<String, Object> map) {
		return selectList("ss01_003_tMapper.selectPyeongga", map);
	}
}
