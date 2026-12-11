package cg.ins.jg.jg01.service.impl;

import java.util.List;
import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * 지급 현황·대사 DAO
 */
@Repository("jg01_001_tDAO")
public class jg01_001_tDAO extends EgovAbstractMapper {

	public List<Map<String, Object>> selectMain(Map<String, Object> map) {
		return selectList("jg01_001_tMapper.selectMain", map);
	}

	public List<Map<String, Object>> selectDaesa(Map<String, Object> map) {
		return selectList("jg01_001_tMapper.selectDaesa", map);
	}

	public List<Map<String, Object>> selectDaesaM(Map<String, Object> map) {
		return selectList("jg01_001_tMapper.selectDaesaM", map);
	}

	/* ---------------------------------------------------------------- 은행 전송 */

	public int updateSend(Map<String, Object> map) {
		return update("jg01_001_tMapper.updateSend", map);
	}

	/* ---------------------------------------------------------------- 대사 */

	public int insertDaesaM(Map<String, Object> map) {
		return insert("jg01_001_tMapper.insertDaesaM", map);
	}

	/** 기준일 대사 행 잠금 → 같은 날짜 대사를 한 줄로 세움 */
	public String selectDaesaMForUpdate(Map<String, Object> map) {
		return selectOne("jg01_001_tMapper.selectDaesaMForUpdate", map);
	}

	public List<Map<String, Object>> selectDaesaOrders(Map<String, Object> map) {
		return selectList("jg01_001_tMapper.selectDaesaOrders", map);
	}

	public List<Map<String, Object>> selectDaesaBank(Map<String, Object> map) {
		return selectList("jg01_001_tMapper.selectDaesaBank", map);
	}

	public int deleteDaesaH(Map<String, Object> map) {
		return delete("jg01_001_tMapper.deleteDaesaH", map);
	}

	public int insertDaesaH(Map<String, Object> map) {
		return insert("jg01_001_tMapper.insertDaesaH", map);
	}

	public int updateJigeupWanryo(Map<String, Object> map) {
		return update("jg01_001_tMapper.updateJigeupWanryo", map);
	}

	public int updateJigeupSilpae(Map<String, Object> map) {
		return update("jg01_001_tMapper.updateJigeupSilpae", map);
	}

	public String selectSagoNo(Map<String, Object> map) {
		return selectOne("jg01_001_tMapper.selectSagoNo", map);
	}

	public int updateSagoWanryo(Map<String, Object> map) {
		return update("jg01_001_tMapper.updateSagoWanryo", map);
	}

	public int updateDaesaM(Map<String, Object> map) {
		return update("jg01_001_tMapper.updateDaesaM", map);
	}
}
