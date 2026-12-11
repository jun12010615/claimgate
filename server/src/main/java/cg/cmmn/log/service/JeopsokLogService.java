package cg.cmmn.log.service;

import java.util.Map;

public interface JeopsokLogService {

	/** 로그인 이력 결과 코드 */
	String LOGIN_SUCCESS = "S";
	String LOGIN_FAIL    = "F";
	String LOGIN_LOCKED  = "L";
	String LOGOUT        = "O";

	/*
	 * 개인정보 접속기록 1건 (요청이 끝난 뒤 인터셉터가 호출, 업무 트랜잭션과 별개)
	 */
	void insertJeopsokLog(Map<String, Object> map);

	/*
	 * 로그인 이력 1건 (업무 결과와 무관하게 커밋되도록 별도 트랜잭션)
	 */
	void insertLoginHist(String userNo, String rsltCd, String clientIp, String userAgent);

	/*
	 * 직전 로그인 성공 일시·IP + 그 뒤 실패 횟수
	 */
	Map<String, Object> selectLastLogin(String userNo);
}
