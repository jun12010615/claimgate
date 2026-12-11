package cg.ins.ss.ss01.service;

import java.util.List;
import java.util.Map;

import cg.cmmn.session.SessionUser;

/**
 * 심사 결재 (ss01_002_t) — Gate 1 확인 + Gate 2 정확히 한 번 지급
 */
public interface ss01_002_tService {

	/*
	 * 조회 : 결재 목록 (팀장은 자기 팀)
	 */
	List<Map<String, Object>> selectMain(Map<String, Object> map);

	/*
	 * 저장 : 승인 (지급 → 50 + 지급 지시 / 부지급 → 80). 같은 멱등키 재요청은 처음 결과를 반환
	 * 반환: JIGEUP_NO, JIGEUP_AMT, AFTER_SANGTAE_CD, REPLAY_YN
	 */
	Map<String, Object> saveApprove(Map<String, Object> param, SessionUser user);

	/*
	 * 저장 : 반려 (40 → 30, 사유 필수)
	 */
	void saveReject(Map<String, Object> param, SessionUser user);
}
