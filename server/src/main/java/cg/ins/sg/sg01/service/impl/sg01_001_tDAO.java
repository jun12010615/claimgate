package cg.ins.sg.sg01.service.impl;

import java.util.List;
import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * 사고 접수·배정 DAO
 */
@Repository("sg01_001_tDAO")
public class sg01_001_tDAO extends EgovAbstractMapper {

	public List<Map<String, Object>> selectMain(Map<String, Object> map) {
		return selectList("sg01_001_tMapper.selectMain", map);
	}

	public Map<String, Object> selectSago(Map<String, Object> map) {
		return selectOne("sg01_001_tMapper.selectSago", map);
	}

	public Map<String, Object> selectNewSagoNo() {
		return selectOne("sg01_001_tMapper.selectNewSagoNo");
	}

	public int selectSajeongsaCnt(Map<String, Object> map) {
		Integer cnt = selectOne("sg01_001_tMapper.selectSajeongsaCnt", map);
		return cnt == null ? 0 : cnt;
	}

	public int insertMain(Map<String, Object> map) {
		return insert("sg01_001_tMapper.insertMain", map);
	}

	public int updateMain(Map<String, Object> map) {
		return update("sg01_001_tMapper.updateMain", map);
	}

	public int updateChwiso(Map<String, Object> map) {
		return update("sg01_001_tMapper.updateChwiso", map);
	}
}
