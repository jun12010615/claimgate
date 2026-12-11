package cg.ins.jg.bank.service.impl;

import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * 모의 은행 DAO
 */
@Repository("mockEunhaengDAO")
public class MockEunhaengDAO extends EgovAbstractMapper {

	public int insertCheori(Map<String, Object> map) {
		return insert("MockEunhaengMapper.insertCheori", map);
	}
}
