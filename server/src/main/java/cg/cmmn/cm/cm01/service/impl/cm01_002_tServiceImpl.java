package cg.cmmn.cm.cm01.service.impl;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import javax.annotation.Resource;

import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.springframework.stereotype.Service;

import cg.cmmn.cm.cm01.service.cm01_002_tService;
import cg.cmmn.exception.BizException;
import cg.cmmn.session.SessionUser;

/**
 * <pre>
 * @title   접속기록 조회 (관리자 전용, 조회만)
 * @desc    cm01_002_tServiceImpl
 * </pre>
 *
 * 개인정보 처리 시스템은 접속기록을 1년 이상 보관하고 정기적으로 점검해야 한다.
 * 이 화면은 그 점검용: 대량 조회 / 업무시간 외 / 권한 없는 화면 접근 / 계정 잠김 / 없는 사번 시도를 "점검 사유"로 표시.
 * 기록을 고치거나 지우는 기능은 일부러 만들지 않는다.
 *
 * @since   2026. 12. 12.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 12.     강준일      최초작성
 */
@Service("cm01_002_tService")
public class cm01_002_tServiceImpl extends EgovAbstractServiceImpl implements cm01_002_tService {

	private static final DateTimeFormatter YMD = DateTimeFormatter.ofPattern("uuuuMMdd").withResolverStyle(ResolverStyle.STRICT);

	/** 조회 기간 최대 일수 (기록이 많아 DB 부하 방지) */
	private static final int MAX_DAYS = 92;

	@Resource(name = "cm01_002_tDAO")
	private cm01_002_tDAO dao;

	@Override
	public List<Map<String, Object>> selectLogin(Map<String, Object> map, SessionUser user) {
		requireAdmin(user);
		checkPeriod(map);
		return dao.selectLogin(map);
	}

	@Override
	public List<Map<String, Object>> selectJeopsok(Map<String, Object> map, SessionUser user) {
		requireAdmin(user);
		checkPeriod(map);
		map.put("DAERYANG_CNT", DAERYANG_CNT);
		return dao.selectJeopsok(map);
	}

	@Override
	public List<Map<String, Object>> selectPgmCbo(Map<String, Object> map, SessionUser user) {
		requireAdmin(user);
		return dao.selectPgmCbo(map);
	}

	/** 기간 필수·최대 92일. 종료일 다음날(TO_DT_NEXT)을 만들어 "종료일 23:59:59까지"를 인덱스 범위로 조회 */
	private static void checkPeriod(Map<String, Object> map) {
		LocalDate from = parse(map.get("FROM_DT"));
		LocalDate to   = parse(map.get("TO_DT"));
		if (from == null || to == null) {
			throw new BizException("조회기간은 필수입력항목입니다.");
		}
		if (from.isAfter(to)) {
			throw new BizException("조회기간 시작일이 종료일보다 클 수 없습니다.");
		}
		if (ChronoUnit.DAYS.between(from, to) > MAX_DAYS) {
			throw new BizException("조회기간은 최대 " + MAX_DAYS + "일입니다.");
		}
		map.put("FROM_DT", from.format(YMD));
		map.put("TO_DT_NEXT", to.plusDays(1).format(YMD));
	}

	private static LocalDate parse(Object o) {
		if (o == null || o.toString().isBlank()) {
			return null;
		}
		try {
			return LocalDate.parse(o.toString().trim(), YMD);
		} catch (DateTimeParseException e) {
			return null;
		}
	}

	private static void requireAdmin(SessionUser user) {
		if (user == null || !user.hasGwonhan(SessionUser.GWONHAN_ADMIN)) {
			throw new BizException("접속기록 조회 권한이 없습니다.");
		}
	}
}
