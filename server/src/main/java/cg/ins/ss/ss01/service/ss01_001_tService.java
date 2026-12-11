package cg.ins.ss.ss01.service;

import java.util.List;
import java.util.Map;

import cg.cmmn.session.SessionUser;

/**
 * 심사 등록 (ss01_001_t) — 손해사정사가 자기 배정 건을 심사하고 결재를 요청한다
 */
public interface ss01_001_tService {

	/*
	 * 조회 : 심사 대상 목록 (사정사는 자기 배정 건, 관리자는 전체)
	 */
	List<Map<String, Object>> selectMain(Map<String, Object> map);

	/*
	 * 저장 : 심사 시작 (20 → 30)
	 */
	void saveStart(Map<String, Object> param, SessionUser user);

	/*
	 * 저장 : 심사 내용 임시 저장 (30 유지, 지급예정액은 서버 계산)
	 */
	void saveMain(Map<String, Object> param, SessionUser user);

	/*
	 * 저장 : 심사 내용 저장 + 결재요청 (30 → 40) 한 트랜잭션
	 */
	void saveRequest(Map<String, Object> param, SessionUser user);
}
