package cg.cmmn.cm.cm01.service;

import java.util.List;
import java.util.Map;

import cg.cmmn.session.SessionUser;

public interface cm01_001_tService {

	/*
	 * 조회 : 사용자 목록 (비밀번호 해시 제외)
	 */
	List<Map<String, Object>> selectMain(Map<String, Object> map, SessionUser user);

	/*
	 * 저장 : 등록(임시 비밀번호 발급) / 수정. 등록한 사용자의 임시 비밀번호 목록을 돌려준다 (이 응답에서 한 번만)
	 */
	List<Map<String, Object>> saveMain(List<Map<String, Object>> dsMain, SessionUser user);

	/*
	 * 저장 : 비밀번호 초기화 → 임시 비밀번호 반환
	 */
	String saveResetPassword(Map<String, Object> map, SessionUser user);

	/*
	 * 저장 : 잠금 해제
	 */
	void saveUnlock(Map<String, Object> map, SessionUser user);
}
