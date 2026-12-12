package cg.cmmn.home.service;

import java.util.List;
import java.util.Map;

import cg.cmmn.session.SessionUser;

public interface HomeService {

	/*
	 * 조회 : 로그인 사용자 역할별 "내 할 일" (처리 대기 건수 + 이동할 화면·조회 조건)
	 */
	List<Map<String, Object>> selectMyTask(Map<String, Object> map, SessionUser user);
}
