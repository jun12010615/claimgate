package cg.cmmn.login.service;

import java.util.List;
import java.util.Map;

public interface LoginService {

	/** 실패 허용 횟수. 이 횟수 이상 틀리면 잠금 */
	int MAX_FAIL_CNT = 5;

	/*
	 * 로그인 (실패횟수 갱신이 있어 update*: 트랜잭션 대상)
	 */
	LoginResult updateLogin(String userNo, String password);

	/*
	 * 조회 : 권한별 메뉴
	 */
	List<Map<String, Object>> selectMenu(String gwonhanCd);

	/*
	 * 조회 : 화면 사용 권한 여부
	 */
	boolean hasPgmAuth(String pgmId, String gwonhanCd);
}
