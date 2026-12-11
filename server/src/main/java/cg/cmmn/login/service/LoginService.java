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
	 * 본인 비밀번호 변경 (현재 비밀번호 확인 → 정책 검사 → 변경, 변경 강제 해제)
	 */
	PasswordChangeResult updatePassword(String userNo, String curPassword, String newPassword);

	/*
	 * 조회 : 권한별 메뉴
	 */
	List<Map<String, Object>> selectMenu(String gwonhanCd);

	/*
	 * 조회 : 화면 사용 권한 여부
	 */
	boolean hasPgmAuth(String pgmId, String gwonhanCd);

	/*
	 * 조회 : 세션이 아직 유효한 계정인지 (사용 중, 잠기지 않음, 로그인 이후 관리자 변경 없음)
	 */
	boolean isSessionValid(String userNo, long sessionVersionNo);
}
