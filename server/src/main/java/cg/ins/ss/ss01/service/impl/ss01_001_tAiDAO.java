package cg.ins.ss.ss01.service.impl;

import java.util.List;
import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * <pre>
 * @title   심사 등록 > AI 심사 보조
 * @desc    ss01_001_tAiDAO
 * @package cg.ins.ss.ss01.service.impl
 * </pre>
 *
 * @since   2026. 12. 12.
 */
@Repository("ss01_001_tAiDAO")
public class ss01_001_tAiDAO extends EgovAbstractMapper {

	public Map<String, Object> selectAiInput(Map<String, Object> map) {
		return selectOne("ss01_001_tAiMapper.selectAiInput", map);
	}

	public List<Map<String, Object>> selectPastSago(Map<String, Object> map) {
		return selectList("ss01_001_tAiMapper.selectPastSago", map);
	}

	public Map<String, Object> selectSagoOwner(Map<String, Object> map) {
		return selectOne("ss01_001_tAiMapper.selectSagoOwner", map);
	}

	/** 같은 입력으로 성공한 결과의 번호 (없으면 null) */
	public Long selectCacheNo(Map<String, Object> map) {
		return selectOne("ss01_001_tAiMapper.selectCacheNo", map);
	}

	public int selectTodayCnt() {
		Integer n = selectOne("ss01_001_tAiMapper.selectTodayCnt");
		return n == null ? 0 : n;
	}

	public Long selectNewGeomtoNo() {
		return selectOne("ss01_001_tAiMapper.selectNewGeomtoNo");
	}

	public int insertGeomtoM(Map<String, Object> map) {
		return insert("ss01_001_tAiMapper.insertGeomtoM", map);
	}

	public int insertGeomtoD(Map<String, Object> map) {
		return insert("ss01_001_tAiMapper.insertGeomtoD", map);
	}

	public Map<String, Object> selectGeomtoM(Map<String, Object> map) {
		return selectOne("ss01_001_tAiMapper.selectGeomtoM", map);
	}

	public List<Map<String, Object>> selectGeomtoD(Map<String, Object> map) {
		return selectList("ss01_001_tAiMapper.selectGeomtoD", map);
	}

	public Map<String, Object> selectPyeonggaItem(Map<String, Object> map) {
		return selectOne("ss01_001_tAiMapper.selectPyeonggaItem", map);
	}

	public int updatePyeongga(Map<String, Object> map) {
		return update("ss01_001_tAiMapper.updatePyeongga", map);
	}

	public int insertPyeongga(Map<String, Object> map) {
		return insert("ss01_001_tAiMapper.insertPyeongga", map);
	}

	public int deletePyeongga(Map<String, Object> map) {
		return delete("ss01_001_tAiMapper.deletePyeongga", map);
	}
}
