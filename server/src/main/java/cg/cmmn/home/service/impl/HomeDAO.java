package cg.cmmn.home.service.impl;

import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * 홈 "내 할 일" DAO (건수만 조회)
 */
@Repository("homeDAO")
public class HomeDAO extends EgovAbstractMapper {

	public Map<String, Object> selectJeopsuCnt(Map<String, Object> map) {
		return selectOne("HomeMapper.selectJeopsuCnt", map);
	}

	public int selectTodayJeopsuCnt(Map<String, Object> map) {
		return selectOne("HomeMapper.selectTodayJeopsuCnt", map);
	}

	public Map<String, Object> selectGyeoljaeCnt(Map<String, Object> map) {
		return selectOne("HomeMapper.selectGyeoljaeCnt", map);
	}

	public Map<String, Object> selectSimsaCnt(Map<String, Object> map) {
		return selectOne("HomeMapper.selectSimsaCnt", map);
	}

	public Map<String, Object> selectJigeupCnt(Map<String, Object> map) {
		return selectOne("HomeMapper.selectJigeupCnt", map);
	}
}
