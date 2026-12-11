package cg.cmmn.cm.cm01.service.impl;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import javax.annotation.Resource;

import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import cg.cmmn.cm.cm01.service.cm01_001_tService;
import cg.cmmn.exception.BizException;
import cg.cmmn.login.service.PasswordPolicy;
import cg.cmmn.nexacro.NxDataset;
import cg.cmmn.session.SessionUser;
import cg.cmmn.util.ValueUtil;

/**
 * <pre>
 * @title   사용자 관리 (관리자 전용)
 * @desc    cm01_001_tServiceImpl
 * @package cg.cmmn.cm.cm01.service.impl
 * </pre>
 *
 * 사내 시스템이라 회원가입이 없다 → 관리자가 계정을 만들고 임시 비밀번호를 전달,
 * 사용자는 첫 로그인 때 반드시 자기 비밀번호로 바꾼다 (관리자도 사용자 비밀번호를 모르는 상태가 됨).
 *
 * 규칙
 * <ul>
 *   <li>계정 삭제 없음 → 사용중지 (처리 이력의 INS_ID·CHURI_ID가 가리키는 사람이 사라지면 안 됨)</li>
 *   <li>손해사정사(02)·심사팀장(03)은 팀 필수 (팀 단위로 배정·결재 범위가 정해짐)</li>
 *   <li>관리자 본인은 자기 권한을 내리거나 사용중지할 수 없음 → 관리자가 0명이 되는 일을 막음</li>
 *   <li>진행 중(배정·심사중·결재요청) 담당 사고가 있는 사람은 사용중지·권한·팀 변경 불가 → 먼저 재배정</li>
 *   <li>모든 변경은 VERSION_NO 조건부 UPDATE + 버전 +1 → 동시 수정 방지, 해당 사용자의 기존 세션은 다음 요청에서 끊김</li>
 * </ul>
 *
 * @since   2026. 12. 12.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 12.     강준일      최초작성
 */
@Service("cm01_001_tService")
public class cm01_001_tServiceImpl extends EgovAbstractServiceImpl implements cm01_001_tService {

	/** 사번: 영문 대문자·숫자 4~20자 */
	private static final Pattern USER_NO = Pattern.compile("^[A-Z0-9]{4,20}$");

	@Resource(name = "cm01_001_tDAO")
	private cm01_001_tDAO dao;

	@Resource(name = "passwordEncoder")
	private PasswordEncoder passwordEncoder;

	@Override
	public List<Map<String, Object>> selectMain(Map<String, Object> map, SessionUser user) {
		requireAdmin(user);
		return dao.selectMain(map);
	}

	@Override
	public List<Map<String, Object>> saveMain(List<Map<String, Object>> dsMain, SessionUser user) {
		requireAdmin(user);
		if (dsMain.isEmpty()) {
			throw new BizException("변경된 데이터가 존재하지 않습니다.");
		}

		List<Map<String, Object>> tempList = new ArrayList<>();
		for (Map<String, Object> row : dsMain) {
			String type = (String) row.get(NxDataset.ROWTYPE_KEY);
			if ("D".equals(type)) {
				throw new BizException("[" + row.get("USER_NO") + "] 사용자는 삭제할 수 없습니다. 사용여부를 '미사용'으로 바꾸세요.");
			}
			if ("U".equals(type)) {
				updateRow(row, user);
			}
		}
		for (Map<String, Object> row : dsMain) {
			if ("I".equals(row.get(NxDataset.ROWTYPE_KEY))) {
				tempList.add(insertRow(row));
			}
		}
		return tempList;
	}

	/* ------------------------------------------------------------------ 등록 */

	private Map<String, Object> insertRow(Map<String, Object> row) {
		String userNo = ValueUtil.isBlank(row.get("USER_NO")) ? "" : row.get("USER_NO").toString().trim().toUpperCase(Locale.ROOT);
		row.put("USER_NO", userNo);
		String label = "신규 - " + userNo;

		if (!USER_NO.matcher(userNo).matches()) {
			throw new BizException("[" + label + "] 사번은 영문 대문자·숫자 4~20자로 입력하세요.");
		}
		if (ValueUtil.isBlank(row.get("SAYONG_YN"))) {
			row.put("SAYONG_YN", "Y");
		}
		validateRow(row, label);
		if (dao.selectUser(row) != null) {
			throw new BizException("[" + label + "] 이미 사용 중인 사번입니다.");
		}

		String temp = PasswordPolicy.generateTemp(userNo);
		row.put("PASSWORD_HASH", passwordEncoder.encode(temp));
		dao.insertUser(row);

		Map<String, Object> rtn = new LinkedHashMap<>();
		rtn.put("USER_NO", userNo);
		rtn.put("USER_NM", row.get("USER_NM"));
		rtn.put("TEMP_PASSWORD", temp);
		return rtn;
	}

	/* ------------------------------------------------------------------ 수정 */

	private void updateRow(Map<String, Object> row, SessionUser user) {
		Map<String, Object> cur = loadCurrent(row);
		String label = String.valueOf(cur.get("USER_NO"));
		validateRow(row, label);

		boolean self       = label.equals(user.userNo());
		boolean gwonhanChg = !ValueUtil.sameValue(cur.get("GWONHAN_CD"), row.get("GWONHAN_CD"));
		boolean teamChg    = !ValueUtil.sameValue(cur.get("TEAM_CD"), row.get("TEAM_CD"));
		boolean stopChg    = "Y".equals(cur.get("SAYONG_YN")) && "N".equals(row.get("SAYONG_YN"));
		boolean anyChg     = gwonhanChg || teamChg
				|| !ValueUtil.sameValue(cur.get("USER_NM"), row.get("USER_NM"))
				|| !ValueUtil.sameValue(cur.get("SAYONG_YN"), row.get("SAYONG_YN"));
		if (!anyChg) {
			return;   // 바뀐 게 없으면 버전을 올리지 않음 (올리면 그 사용자의 세션이 괜히 끊김)
		}

		if (self && (gwonhanChg || stopChg)) {
			throw new BizException("[" + label + "] 본인의 권한 변경이나 사용중지는 할 수 없습니다. (관리자가 없어지는 것을 막기 위함)");
		}
		if (gwonhanChg || teamChg || stopChg) {
			int cnt = dao.selectJinhaengCnt(row);
			if (cnt > 0) {
				throw new BizException("[" + label + "] 진행 중인 담당 사고가 " + cnt + "건 있습니다. 재배정한 후 권한·팀 변경이나 사용중지를 하세요.");
			}
		}

		if (dao.updateUser(row) != 1) {
			throw conflict(label);
		}
	}

	/* ------------------------------------------------------------------ 비밀번호 초기화 / 잠금 해제 */

	@Override
	public String saveResetPassword(Map<String, Object> map, SessionUser user) {
		requireAdmin(user);
		Map<String, Object> cur = loadCurrent(map);
		String userNo = String.valueOf(cur.get("USER_NO"));
		if (userNo.equals(user.userNo())) {
			throw new BizException("[" + userNo + "] 본인 비밀번호는 상단의 [비밀번호 변경]에서 바꾸세요.");
		}
		if (!"Y".equals(cur.get("SAYONG_YN"))) {
			throw new BizException("[" + userNo + "] 사용중지된 사용자입니다. 사용여부를 먼저 바꾸세요.");
		}

		String temp = PasswordPolicy.generateTemp(userNo);
		map.put("PASSWORD_HASH", passwordEncoder.encode(temp));
		if (dao.updateResetPassword(map) != 1) {
			throw conflict(userNo);
		}
		return temp;
	}

	@Override
	public void saveUnlock(Map<String, Object> map, SessionUser user) {
		requireAdmin(user);
		Map<String, Object> cur = loadCurrent(map);
		String userNo = String.valueOf(cur.get("USER_NO"));
		if (ValueUtil.toDecimal(cur.get("LOGIN_FAIL_CNT")).intValue() == 0) {
			throw new BizException("[" + userNo + "] 잠긴 계정이 아닙니다.");
		}
		if (dao.updateUnlock(map) != 1) {
			throw conflict(userNo);
		}
	}

	/* ------------------------------------------------------------------ 공통 */

	/** 화면 권한은 인터셉터가 먼저 막지만, 서비스도 직접 확인한다 (다른 경로로 호출될 때 대비) */
	private static void requireAdmin(SessionUser user) {
		if (user == null || !user.hasGwonhan(SessionUser.GWONHAN_ADMIN)) {
			throw new BizException("사용자 관리 권한이 없습니다.");
		}
	}

	/** DB 현재값 + 버전 확인 (클라이언트가 보낸 원본값은 믿지 않음) */
	private Map<String, Object> loadCurrent(Map<String, Object> row) {
		if (ValueUtil.isBlank(row.get("USER_NO"))) {
			throw new BizException("사번이 없는 행은 처리할 수 없습니다.");
		}
		Map<String, Object> cur = dao.selectUser(row);
		if (cur == null) {
			throw new BizException("[" + row.get("USER_NO") + "] 대상이 없습니다.");
		}
		if (!ValueUtil.sameValue(cur.get("VERSION_NO"), row.get("VERSION_NO"))) {
			throw conflict(String.valueOf(cur.get("USER_NO")));
		}
		return cur;
	}

	private void validateRow(Map<String, Object> row, String label) {
		if (ValueUtil.isBlank(row.get("USER_NM"))) {
			throw new BizException("[" + label + "] 이름 은(는) 필수입력항목입니다.");
		}
		row.put("USER_NM", row.get("USER_NM").toString().trim());
		if (row.get("USER_NM").toString().getBytes(StandardCharsets.UTF_8).length > 50) {
			throw new BizException("[" + label + "] 이름 이(가) 너무 깁니다. (최대 50바이트, 한글 약 16자)");
		}
		if (!dao.isValidCode("CM010", row.get("GWONHAN_CD"))) {
			throw new BizException("[" + label + "] 권한 을(를) 선택하세요.");
		}
		Object gwonhan = row.get("GWONHAN_CD");
		if (ValueUtil.isBlank(row.get("TEAM_CD"))) {
			row.put("TEAM_CD", null);
			if (SessionUser.GWONHAN_SAJEONGSA.equals(gwonhan) || SessionUser.GWONHAN_TEAMJANG.equals(gwonhan)) {
				throw new BizException("[" + label + "] 손해사정사·심사팀장은 팀 이(가) 필수입니다.");
			}
		} else if (!dao.isValidCode("CM020", row.get("TEAM_CD"))) {
			throw new BizException("[" + label + "] 팀 코드가 올바르지 않습니다.");
		}
		if (!"Y".equals(row.get("SAYONG_YN")) && !"N".equals(row.get("SAYONG_YN"))) {
			throw new BizException("[" + label + "] 사용여부가 올바르지 않습니다.");
		}
	}

	private static BizException conflict(String label) {
		return new BizException("[" + label + "] 다른 사용자가 먼저 변경했습니다. 다시 조회한 후 처리하세요.");
	}
}
