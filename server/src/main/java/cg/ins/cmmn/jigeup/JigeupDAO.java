package cg.ins.cmmn.jigeup;

import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * Gate 2 지급 지시 DAO
 */
@Repository("jigeupDAO")
public class JigeupDAO extends EgovAbstractMapper {

	/** 멱등키로 기존 지급 조회 (없으면 null) */
	public Map<String, Object> selectByIdemKey(String idemKey) {
		return selectOne("JigeupMapper.selectByIdemKey", idemKey);
	}

	public String selectNewJigeupNo() {
		return selectOne("JigeupMapper.selectNewJigeupNo");
	}

	/** UNIQUE(SAGO_NO), UNIQUE(IDEM_KEY) 위반 시 DuplicateKeyException */
	public int insertJigeup(Map<String, Object> map) {
		return insert("JigeupMapper.insertJigeup", map);
	}
}
