package cg.ins.ss.ss01.service.impl;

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

import cg.cmmn.exception.BizException;
import cg.cmmn.session.SessionUser;
import cg.cmmn.util.ValueUtil;
import cg.ins.ss.ss01.service.ss01_003_tService;

/**
 * <pre>
 * @title   AI 품질 현황 (관리자 전용, 조회만)
 * @desc    ss01_003_tServiceImpl
 * @package cg.ins.ss.ss01.service.impl
 * </pre>
 *
 * AI를 "넣었다"에서 끝내지 않고 "얼마나 쓸모 있었나"를 숫자로 본다
 * <pre>
 *  - 단위: 프롬프트 버전 × 모델 (AiPrompt.VERSION을 올리면 새 줄이 생겨 전후 비교가 됨)
 *  - 실패율    : (실패 + 응답거절) / 검토 수
 *  - 환각률    : 근거 인용 중 원문에서 찾지 못한 비율 (QuoteVerifier 결과, 사람 평가 없이 자동)
 *  - 도움 비율 : 담당자 평가 중 "도움됨" 비율 (사람 평가)
 *  - 아래 목록의 "틀림" 항목이 다음 프롬프트를 고칠 재료
 * </pre>
 *
 * @since   2026. 12. 12.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 12.     강준일      최초작성
 */
@Service("ss01_003_tService")
public class ss01_003_tServiceImpl extends EgovAbstractServiceImpl implements ss01_003_tService {

	private static final DateTimeFormatter YMD = DateTimeFormatter.ofPattern("uuuuMMdd").withResolverStyle(ResolverStyle.STRICT);

	/** 조회 기간 최대 일수 (집계라 접속기록보다 넉넉히) */
	private static final int MAX_DAYS = 366;

	@Resource(name = "ss01_003_tDAO")
	private ss01_003_tDAO dao;

	@Override
	public List<Map<String, Object>> selectMain(Map<String, Object> map, SessionUser user) {
		requireAdmin(user);
		checkPeriod(map);
		return dao.selectMain(map);
	}

	@Override
	public List<Map<String, Object>> selectPyeongga(Map<String, Object> map, SessionUser user) {
		requireAdmin(user);
		checkPeriod(map);
		Object cd = map.get("PYEONGGA_CD");
		if (ValueUtil.isBlank(cd)) {
			map.put("PYEONGGA_CD", "02");
		} else if (!"01".equals(cd.toString()) && !"02".equals(cd.toString())) {
			throw new BizException("평가 구분이 올바르지 않습니다.");
		}
		return dao.selectPyeongga(map);
	}

	/** 기간 필수·최대 366일. 종료일 다음날(TO_DT_NEXT)로 "종료일 23:59:59까지" 조회 */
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
			throw new BizException("AI 품질 현황 조회 권한이 없습니다.");
		}
	}
}
