package cg.cmmn.cm.cm01.service;

import java.util.List;
import java.util.Map;

import cg.cmmn.session.SessionUser;

public interface cm01_002_tService {

	/** 응답 건수가 이 값 이상이면 "대량 조회" 점검 대상 */
	int DAERYANG_CNT = 100;

	/*
	 * 조회 : 로그인 이력
	 */
	List<Map<String, Object>> selectLogin(Map<String, Object> map, SessionUser user);

	/*
	 * 조회 : 개인정보 접속기록
	 */
	List<Map<String, Object>> selectJeopsok(Map<String, Object> map, SessionUser user);

	/*
	 * 조회 : 화면 콤보
	 */
	List<Map<String, Object>> selectPgmCbo(Map<String, Object> map, SessionUser user);
}
