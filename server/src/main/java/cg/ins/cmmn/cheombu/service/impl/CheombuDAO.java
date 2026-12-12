package cg.ins.cmmn.cheombu.service.impl;

import java.util.List;
import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * 사고 첨부 서류 DAO
 */
@Repository("cheombuDAO")
public class CheombuDAO extends EgovAbstractMapper {

	public Map<String, Object> selectSago(Map<String, Object> map) {
		return selectOne("CheombuMapper.selectSago", map);
	}

	/** 사고 행 잠금 (업로드·삭제 중 상태가 결재요청으로 바뀌지 않게) */
	public String selectSagoForUpdate(Map<String, Object> map) {
		return selectOne("CheombuMapper.selectSagoForUpdate", map);
	}

	public List<Map<String, Object>> selectList(Map<String, Object> map) {
		return selectList("CheombuMapper.selectList", map);
	}

	public int selectCnt(Map<String, Object> map) {
		Integer n = selectOne("CheombuMapper.selectCnt", map);
		return n == null ? 0 : n;
	}

	public Map<String, Object> selectFile(Map<String, Object> map) {
		return selectOne("CheombuMapper.selectFile", map);
	}

	public Long selectNewNo() {
		return selectOne("CheombuMapper.selectNewNo");
	}

	public int insertCheombu(Map<String, Object> map) {
		return insert("CheombuMapper.insertCheombu", map);
	}

	public int updateDel(Map<String, Object> map) {
		return update("CheombuMapper.updateDel", map);
	}
}
