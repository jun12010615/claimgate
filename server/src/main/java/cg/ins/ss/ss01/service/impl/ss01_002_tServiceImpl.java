package cg.ins.ss.ss01.service.impl;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import javax.annotation.Resource;

import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import cg.cmmn.exception.BizException;
import cg.cmmn.session.SessionUser;
import cg.cmmn.util.ValueUtil;
import cg.ins.cmmn.InsComDAO;
import cg.ins.cmmn.SagoSangtae;
import cg.ins.cmmn.jigeup.JigeupDAO;
import cg.ins.ss.ss01.service.ss01_001_tAiService;
import cg.ins.ss.ss01.service.ss01_002_tService;

/**
 * <pre>
 * @title   심사 결재 (Gate 1 확인 + Gate 2 정확히 한 번 지급)
 * @desc    ss01_002_tServiceImpl
 * @package cg.ins.ss.ss01.service.impl
 * </pre>
 *
 * 승인 처리 순서 (한 트랜잭션)
 * <pre>
 *  0. 멱등키로 이미 처리된 요청인지 확인 → 처리됐으면 처음 결과를 그대로 반환 (재시도·더블클릭)
 *  1. 사고 행 잠금(SELECT FOR UPDATE) → 멱등키 다시 확인 (앞 요청이 끝난 뒤라 확정적)
 *  2. 권한·팀 범위 → 현재 상태·버전 → 결재자 ≠ 심사자 → Gate 1 (고위험이면 확인 사유 필수) → 지급 정보 검증
 *     → 상태 조건부 UPDATE (40 → 50/80)
 *  3. 지급 지시 INSERT — 금액은 DB 심사 결과에서. UNIQUE(SAGO_NO, IDEM_KEY)가 최종 방어선
 *  4. 상태 이력
 * </pre>
 *
 * 왜 잠근 뒤 멱등키를 다시 보나
 * <pre>
 *  같은 키로 두 요청이 동시에 오면 둘 다 0번 검사를 통과한다.
 *  뒤에 온 요청이 "충돌" 에러를 받으면 클라이언트는 지급이 됐는지 모른다 → 먼저 처리된 결과를 돌려줘야 진짜 멱등.
 *  잠금 없이 "실패하면 다시 확인"만 하면, 앞 요청이 아직 커밋 전일 때 결과를 못 본다 (DB마다 동작도 다름).
 * </pre>
 *
 * @since   2026. 12. 11.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 11.     강준일      최초작성
 */
@Service("ss01_002_tService")
public class ss01_002_tServiceImpl extends EgovAbstractServiceImpl implements ss01_002_tService {

	private static final Pattern IDEM_KEY = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");
	private static final Pattern GYEJWA   = Pattern.compile("^[0-9-]{8,30}$");

	private static final String GYEOLGWA_JIGEUP   = "01";
	private static final String GYEOLGWA_BUJIGEUP = "02";

	@Resource(name = "ss01_002_tDAO")
	private ss01_002_tDAO dao;

	@Resource(name = "jigeupDAO")
	private JigeupDAO jigeupDAO;

	@Resource(name = "insComDAO")
	private InsComDAO insComDAO;

	@Resource(name = "ss01_001_tAiService")
	private ss01_001_tAiService aiService;

	@Override
	public List<Map<String, Object>> selectMain(Map<String, Object> map) {
		return dao.selectMain(map);
	}

	/* ------------------------------------------------------------------ AI 검토 결과 */

	/**
	 * 결재자가 사정사의 AI 검토 결과를 본다 (4-eyes 판단 보조)
	 * <pre>
	 *  - 저장된 결과만 읽는다: AI를 새로 부르는 코드 경로가 없음 → 비용 0, 결재 화면에서 AI 결과가 바뀌지 않음
	 *  - 권한은 이 화면 기준 (결재 목록과 같은 범위: 팀장 = 자기 팀 사정사가 심사한 건, 관리자 = 전체).
	 *    사정사 화면의 selectAi는 "담당 사정사" 기준이라 팀장이 쓸 수 없고, URL도 화면 권한으로 막힌다
	 * </pre>
	 */
	@Override
	public Map<String, Object> selectAi(Map<String, Object> p, SessionUser user) {
		requireGwonhan(user, "조회");
		String sagoNo = required(p, "SAGO_NO", "사고번호");
		Map<String, Object> cur = dao.selectSagoSimsa(p);
		if (cur == null || outOfTeam(user, cur)) {
			throw new BizException("[" + sagoNo + "] 대상이 없거나 권한이 없습니다.");
		}
		return aiService.selectAiResult(sagoNo, user);
	}

	/** 결재자의 항목 평가: 평가는 업무 당사자(자기 팀 팀장)만 → 관리자는 조회만 */
	@Override
	public void saveAiPyeongga(Map<String, Object> p, SessionUser user) {
		if (user == null || !user.hasGwonhan(SessionUser.GWONHAN_TEAMJANG)) {
			throw new BizException("AI 결과 평가는 담당 사정사와 결재 팀장만 할 수 있습니다.");
		}
		String sagoNo = required(p, "SAGO_NO", "사고번호");
		Map<String, Object> cur = dao.selectSagoSimsa(p);
		if (cur == null || outOfTeam(user, cur)) {
			throw new BizException("[" + sagoNo + "] 대상이 없거나 권한이 없습니다.");
		}
		aiService.saveAiPyeonggaFor(sagoNo, p, "ss01_002_t");
	}

	/* ------------------------------------------------------------------ 승인 */

	@Override
	public Map<String, Object> saveApprove(Map<String, Object> p, SessionUser user) {
		requireGwonhan(user, "결재");
		String sagoNo  = required(p, "SAGO_NO", "사고번호");
		String idemKey = required(p, "IDEM_KEY", "요청키");
		if (!IDEM_KEY.matcher(idemKey).matches()) {
			throw new BizException("요청키 형식이 올바르지 않습니다.");
		}

		// 0. 이미 처리된 요청이면 처음 결과 그대로 (잠금 없이 빠르게)
		Map<String, Object> replay = replayIfProcessed(idemKey, sagoNo);
		if (replay != null) {
			return replay;
		}

		// 1. 사고 행 잠금 → 같은 사고의 결재를 한 줄로 세운다
		//    잠금을 얻었다는 건 앞선 요청이 커밋(또는 롤백)을 끝냈다는 뜻 → 이 시점의 멱등키 확인은 확정적
		//    (처음엔 "UPDATE 0건이면 다시 확인"으로 했는데, 앞 요청이 커밋하기 전이면 못 보는 경합이
		//     반복 동시성 테스트에서 드러나 비관적 락으로 바꿈. 버전 확인은 '오래된 화면' 방지용으로 유지)
		if (dao.selectSagoForUpdate(p) == null) {
			throw new BizException("[" + sagoNo + "] 대상이 없거나 권한이 없습니다.");
		}
		replay = replayIfProcessed(idemKey, sagoNo);
		if (replay != null) {
			return replay;
		}

		// 2. 검증 + 상태 조건부 UPDATE
		Approval ap = validateAndChangeState(p, user, sagoNo);

		// 3. 지급 지시
		Map<String, Object> result = new HashMap<>();
		result.put("SAGO_NO", sagoNo);
		result.put("AFTER_SANGTAE_CD", ap.after.getCode());
		result.put("REPLAY_YN", "N");
		if (ap.amt != null) {
			String jigeupNo = jigeupDAO.selectNewJigeupNo();
			p.put("JIGEUP_NO", jigeupNo);
			p.put("JIGEUP_AMT", ap.amt);   // 클라이언트가 보낸 금액은 쓰지 않는다
			try {
				jigeupDAO.insertJigeup(p);
			} catch (DuplicateKeyException e) {
				// 상태 UPDATE를 통과했으면 여기 올 수 없다. 오면 데이터 이상 → 전체 롤백
				throw new BizException("[" + sagoNo + "] 이미 지급 지시가 생성된 사고입니다.");
			}
			result.put("JIGEUP_NO", jigeupNo);
			result.put("JIGEUP_AMT", ap.amt);
		}

		// 4. 상태 이력
		Object sayu = p.get("UISIM_HWAGIN_SAYU");
		insComDAO.insertSangtaeHist(p, ap.before, ap.after,
				ValueUtil.isBlank(sayu) ? "승인" : "승인(고위험 확인: " + sayu + ")");
		return result;
	}

	/** 검증 통과 후 상태 변경 결과 */
	private static final class Approval {
		private final SagoSangtae before;
		private final SagoSangtae after;
		private final BigDecimal amt;   // 지급이면 DB 심사 결과의 지급예정액, 부지급이면 null

		private Approval(SagoSangtae before, SagoSangtae after, BigDecimal amt) {
			this.before = before;
			this.after = after;
			this.amt = amt;
		}
	}

	/** 권한·상태·4-eyes·Gate 1·계좌 검증 → 상태 조건부 UPDATE + 결재 정보. 실패는 모두 BizException */
	private Approval validateAndChangeState(Map<String, Object> p, SessionUser user, String sagoNo) {
		Map<String, Object> cur = loadCurrent(p, user, sagoNo);
		SagoSangtae before = SagoSangtae.of((String) cur.get("SANGTAE_CD"));
		if (before != SagoSangtae.GYEOLJAE_YOCHEONG) {
			throw new BizException("[" + sagoNo + "] 결재요청 상태가 아닙니다. (현재: " + before.getNm() + ")");
		}

		String gyeolgwa = (String) cur.get("SIMSA_GYEOLGWA_CD");
		SagoSangtae after;
		if (GYEOLGWA_JIGEUP.equals(gyeolgwa)) {
			after = SagoSangtae.JIGEUP_DAEGI;
		} else if (GYEOLGWA_BUJIGEUP.equals(gyeolgwa)) {
			after = SagoSangtae.BUJIGEUP_JONGGYEOL;
		} else {
			throw new BizException("[" + sagoNo + "] 심사 결과(지급/부지급)가 없습니다.");
		}
		SagoSangtae.checkTransit(before, after);

		if (user.userNo().equals(cur.get("SIMSA_ID"))) {
			throw new BizException("[" + sagoNo + "] 본인이 심사한 건은 결재할 수 없습니다.");
		}

		// Gate 1: 고위험 건은 확인 사유 필수
		Object sayu = p.get("UISIM_HWAGIN_SAYU");
		if ("H".equals(cur.get("UISIM_DEUNGGEUP_CD")) && ValueUtil.isBlank(sayu)) {
			throw new BizException("[" + sagoNo + "] 고위험 건은 확인 사유를 입력해야 승인할 수 있습니다.");
		}
		if (ValueUtil.utf8Bytes(sayu) > 1000) {
			throw new BizException("[" + sagoNo + "] 확인 사유가 너무 깁니다. (한글 약 333자)");
		}

		// 지급이면 금액(DB 심사 결과)과 지급 계좌 검증
		BigDecimal amt = null;
		if (after == SagoSangtae.JIGEUP_DAEGI) {
			amt = ValueUtil.toDecimal(cur.get("JIGEUP_YEJEONG_AMT"));
			if (amt == null || amt.signum() <= 0) {
				throw new BizException("[" + sagoNo + "] 지급예정액이 0원이라 지급할 수 없습니다. 심사 결과를 확인하세요.");
			}
			validateAccount(p, sagoNo);
		}

		// 상태 조건부 UPDATE: 0건이면 다른 요청이 먼저 처리 (호출한 쪽에서 같은 키였는지 확인)
		p.put("BEFORE_SANGTAE_CD", before.getCode());
		p.put("AFTER_SANGTAE_CD", after.getCode());
		if (dao.updateSangtae(p) != 1) {
			throw conflict(sagoNo);
		}
		dao.updateGyeoljae(p);
		return new Approval(before, after, amt);
	}

	/* ------------------------------------------------------------------ 반려 */

	@Override
	public void saveReject(Map<String, Object> p, SessionUser user) {
		requireGwonhan(user, "반려");
		String sagoNo = required(p, "SAGO_NO", "사고번호");
		String sayu   = required(p, "SAYU", "반려 사유");
		if (ValueUtil.utf8Bytes(sayu) > 500) {
			throw new BizException("[" + sagoNo + "] 반려 사유가 너무 깁니다. (한글 약 166자)");
		}

		Map<String, Object> cur = loadCurrent(p, user, sagoNo);
		SagoSangtae before = SagoSangtae.of((String) cur.get("SANGTAE_CD"));
		SagoSangtae.checkTransit(before, SagoSangtae.SIMSA);
		if (before != SagoSangtae.GYEOLJAE_YOCHEONG) {
			throw new BizException("[" + sagoNo + "] 결재요청 상태가 아닙니다. (현재: " + before.getNm() + ")");
		}

		p.put("BEFORE_SANGTAE_CD", before.getCode());
		p.put("AFTER_SANGTAE_CD", SagoSangtae.SIMSA.getCode());
		if (dao.updateSangtae(p) != 1) {
			throw conflict(sagoNo);
		}
		insComDAO.insertSangtaeHist(p, before, SagoSangtae.SIMSA, "반려: " + sayu);
	}

	/* ------------------------------------------------------------------ 공통 */

	/**
	 * 같은 멱등키로 이미 지급 지시가 있으면 그 결과(REPLAY_YN=Y), 없으면 null.
	 * 키가 다른 사고에 쓰였으면 예외 (키 재사용·위조)
	 */
	private Map<String, Object> replayIfProcessed(String idemKey, String sagoNo) {
		Map<String, Object> prev = jigeupDAO.selectByIdemKey(idemKey);
		if (prev == null) {
			return null;
		}
		if (!sagoNo.equals(prev.get("SAGO_NO"))) {
			throw new BizException("이미 다른 요청에 사용된 요청키입니다. 화면을 다시 조회하세요.");
		}
		Map<String, Object> r = new HashMap<>();
		r.put("SAGO_NO", sagoNo);
		r.put("JIGEUP_NO", prev.get("JIGEUP_NO"));
		r.put("JIGEUP_AMT", prev.get("JIGEUP_AMT"));
		r.put("AFTER_SANGTAE_CD", SagoSangtae.JIGEUP_DAEGI.getCode());
		r.put("REPLAY_YN", "Y");
		return r;
	}

	/** 현재값 + 팀 범위 + 버전 확인 */
	private Map<String, Object> loadCurrent(Map<String, Object> p, SessionUser user, String sagoNo) {
		Map<String, Object> cur = dao.selectSagoSimsa(p);
		if (cur == null || outOfTeam(user, cur)) {
			throw new BizException("[" + sagoNo + "] 대상이 없거나 권한이 없습니다.");
		}
		if (!ValueUtil.sameValue(cur.get("VERSION_NO"), p.get("VERSION_NO"))) {
			throw conflict(sagoNo);
		}
		return cur;
	}

	private void validateAccount(Map<String, Object> p, String sagoNo) {
		required(p, "EUNHAENG_CD", "지급 은행");
		String gyejwa = required(p, "GYEJWA_NO", "계좌번호");
		required(p, "YEGEUMJU_NM", "예금주");
		if (!insComDAO.isValidCode("CM030", p.get("EUNHAENG_CD"))) {
			throw new BizException("[" + sagoNo + "] 지급 은행 코드가 올바르지 않습니다.");
		}
		if (!GYEJWA.matcher(gyejwa).matches()) {
			throw new BizException("[" + sagoNo + "] 계좌번호는 숫자와 '-'만 입력하세요.");
		}
		if (ValueUtil.utf8Bytes(p.get("YEGEUMJU_NM")) > 50) {
			throw new BizException("[" + sagoNo + "] 예금주가 너무 깁니다.");
		}
	}

	/** 팀장이 다른 팀 사정사가 심사한 건을 다루려 하는지 */
	private static boolean outOfTeam(SessionUser user, Map<String, Object> cur) {
		return user.hasGwonhan(SessionUser.GWONHAN_TEAMJANG)
				&& !ValueUtil.sameValue(user.teamCd(), cur.get("SIMSA_TEAM_CD"));
	}

	private static BizException conflict(String sagoNo) {
		return new BizException("[" + sagoNo + "] 다른 사용자가 먼저 처리했습니다. 다시 조회한 후 확인하세요.");
	}

	private static void requireGwonhan(SessionUser user, String action) {
		if (user == null || !user.hasGwonhan(SessionUser.GWONHAN_TEAMJANG, SessionUser.GWONHAN_ADMIN)) {
			throw new BizException(action + " 권한이 없습니다.");
		}
	}

	private static String required(Map<String, Object> p, String key, String nm) {
		Object v = p.get(key);
		if (ValueUtil.isBlank(v)) {
			throw new BizException(nm + " 은(는) 필수입력항목입니다.");
		}
		return v.toString().trim();
	}
}
