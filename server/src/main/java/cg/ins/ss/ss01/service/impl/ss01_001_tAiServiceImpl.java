package cg.ins.ss.ss01.service.impl;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;

import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import cg.cmmn.exception.BizException;
import cg.cmmn.session.SessionUser;
import cg.cmmn.util.ValueUtil;
import cg.ins.cmmn.SagoSangtae;
import cg.ins.cmmn.ai.AiClient;
import cg.ins.cmmn.ai.AiPrompt;
import cg.ins.cmmn.ai.AiReview;
import cg.ins.cmmn.ai.PiiMasker;
import cg.ins.cmmn.ai.QuoteVerifier;
import cg.ins.ss.ss01.service.ss01_001_tAiService;

/**
 * <pre>
 * @title   심사 등록 > AI 심사 보조
 * @desc    ss01_001_tAiServiceImpl
 * @package cg.ins.ss.ss01.service.impl
 * </pre>
 *
 * AI는 "권고"만 한다
 * <pre>
 *  - 상태·금액·결재를 바꾸는 코드가 이 클래스에 없다. 결과는 별도 테이블에만 쌓이고,
 *    의견 초안도 사정사가 화면에서 직접 가져다 고쳐 써야 심사에 들어간다 (사람이 최종 판단)
 *  - AI가 실패·거절해도 예외가 아니라 결과 코드로 기록 → 심사 업무는 그대로 진행
 * </pre>
 *
 * 처리 순서 (requestAi)
 * <pre>
 *  1. 권한: 배정된 손해사정사, 배정·심사중 상태만
 *  2. 개인정보 가리기(이번 사고 + 같은 증권의 과거 사고) → 프롬프트 → 입력 해시
 *     과거 사고가 새로 접수되면 입력이 달라지므로 캐시도 자연히 새로 호출
 *  3. 같은 입력으로 성공한 결과가 있으면 그대로 반환 (다시 부르지 않음: 비용·재현성)
 *  4. 일일 호출 한도 확인
 *  5. AI 호출 (트랜잭션 밖 → DB 커넥션을 잡지 않음)
 *  6. 인용 확인 (원문에 없는 인용은 표시) + 길이 제한
 *  7. 결과 저장만 짧은 트랜잭션 (마스터 + 항목을 한 번에)
 * </pre>
 *
 * @since   2026. 12. 12.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 12.     강준일      최초작성
 */
@Service("ss01_001_tAiService")
public class ss01_001_tAiServiceImpl extends EgovAbstractServiceImpl implements ss01_001_tAiService {

	private static final Logger LOG = LoggerFactory.getLogger(ss01_001_tAiServiceImpl.class);

	static final String GUBUN_FINDING  = "01";
	static final String GUBUN_DOCUMENT = "02";
	static final String GUBUN_QUESTION = "03";
	static final String GUBUN_BIGYO    = "04";

	static final String PYEONGGA_DOUM    = "01";
	static final String PYEONGGA_TEULLIM = "02";

	private static final int MAX_ITEMS = 5;
	private static final int MAX_BIGYO = 3;
	/** 과거 사고 1건당 보내는 사고 내용 최대 글자 (토큰·비용 상한) */
	private static final int PAST_TEXT_MAX = 1500;

	@Value("${ai.daily.limit:50}")
	private int dailyLimit;

	@Resource(name = "ss01_001_tAiDAO")
	private ss01_001_tAiDAO dao;

	@Resource(name = "aiClient")
	private AiClient aiClient;

	@Resource(name = "txManager")
	private DataSourceTransactionManager txManager;

	private TransactionTemplate tx;

	@PostConstruct
	void init() {
		tx = new TransactionTemplate(txManager);
	}

	/* ------------------------------------------------------------------ 조회 */

	@Override
	public Map<String, Object> selectAi(Map<String, Object> p, SessionUser user) {
		String sagoNo = sagoNo(p);
		Map<String, Object> owner = dao.selectSagoOwner(p);
		if (owner == null || !canView(user, owner)) {
			throw new BizException("[" + sagoNo + "] 대상이 없거나 권한이 없습니다.");
		}
		return load(sagoNo, null, false, user);
	}

	@Override
	public Map<String, Object> selectAiResult(String sagoNo, SessionUser user) {
		return load(sagoNo, null, false, user);
	}

	/* ------------------------------------------------------------------ 항목 평가 */

	@Override
	public void saveAiPyeongga(Map<String, Object> p, SessionUser user) {
		String sagoNo = sagoNo(p);
		Map<String, Object> owner = dao.selectSagoOwner(p);
		if (user == null || !user.hasGwonhan(SessionUser.GWONHAN_SAJEONGSA)
				|| owner == null || !user.userNo().equals(owner.get("DAMDANG_NO"))) {
			throw new BizException("[" + sagoNo + "] 대상이 없거나 권한이 없습니다.");
		}
		saveAiPyeonggaFor(sagoNo, p, "ss01_001_t");
	}

	/**
	 * 평가 = (검토번호, 항목, 평가자)마다 1행. 바꾸면 덮어쓰고, 빈 값이면 지운다
	 * <pre>
	 *  - 항목이 정말 이 사고의 검토인지 DB로 확인 (화면이 보낸 검토번호를 믿지 않음: 다른 사고 항목 평가 방지)
	 *  - UPDATE 먼저 → 0건이면 INSERT. 같은 사람이 동시에 두 번 눌러 INSERT가 겹치면 PK 충돌 → 다시 UPDATE
	 *  - 평가는 AI 결과·심사 상태를 바꾸지 않는다 (품질 통계에만 쓰임)
	 * </pre>
	 */
	@Override
	public void saveAiPyeonggaFor(String sagoNo, Map<String, Object> p, String pgmId) {
		Long geomtoNo  = toNumber(p.get("GEOMTO_NO"), "검토번호");
		Long itemSeq   = toNumber(p.get("ITEM_SEQ"), "항목번호");
		String cd      = ValueUtil.isBlank(p.get("PYEONGGA_CD")) ? "" : p.get("PYEONGGA_CD").toString().trim();
		if (!cd.isEmpty() && !PYEONGGA_DOUM.equals(cd) && !PYEONGGA_TEULLIM.equals(cd)) {
			throw new BizException("평가 값이 올바르지 않습니다.");
		}
		p.put("GEOMTO_NO", geomtoNo);
		p.put("ITEM_SEQ", itemSeq);
		p.put("PYEONGGA_CD", cd);
		p.put("PYEONGGA_PGM_ID", pgmId);

		Map<String, Object> item = dao.selectPyeonggaItem(p);
		if (item == null || !sagoNo.equals(item.get("SAGO_NO"))) {
			throw new BizException("[" + sagoNo + "] 평가할 AI 검토 항목이 없습니다. 다시 조회하세요.");
		}

		if (cd.isEmpty()) {
			dao.deletePyeongga(p);
			return;
		}
		if (dao.updatePyeongga(p) == 0) {
			try {
				dao.insertPyeongga(p);
			} catch (DuplicateKeyException e) {
				dao.updatePyeongga(p);
			}
		}
	}

	/* ------------------------------------------------------------------ 요청 */

	@Override
	public Map<String, Object> requestAi(Map<String, Object> p, SessionUser user) {
		// 1. 권한·상태
		if (user == null || !user.hasGwonhan(SessionUser.GWONHAN_SAJEONGSA)) {
			throw new BizException("AI 검토 요청 권한이 없습니다. (배정된 손해사정사만 요청할 수 있습니다)");
		}
		String sagoNo = sagoNo(p);
		Map<String, Object> c = dao.selectAiInput(p);
		if (c == null || !user.userNo().equals(c.get("DAMDANG_NO"))) {
			throw new BizException("[" + sagoNo + "] 대상이 없거나 권한이 없습니다.");
		}
		SagoSangtae now = SagoSangtae.of((String) c.get("SANGTAE_CD"));
		if (now != SagoSangtae.BAEJEONG && now != SagoSangtae.SIMSA) {
			throw new BizException("[" + sagoNo + "] 배정·심사중 상태에서만 AI 검토를 요청할 수 있습니다. (현재: " + now.getNm() + ")");
		}
		if (ValueUtil.isBlank(c.get("SAGO_NAEYONG"))) {
			throw new BizException("[" + sagoNo + "] 사고 내용이 비어 있어 AI가 검토할 자료가 없습니다.");
		}

		// 2. 마스킹 → 프롬프트 → 해시
		String masked = PiiMasker.mask((String) c.get("SAGO_NAEYONG"), (String) c.get("PIBOHEOMJA_NM"));
		Map<String, Map<String, Object>> past = pastForPrompt(dao.selectPastSago(p), (String) c.get("PIBOHEOMJA_NM"));
		String userPrompt = AiPrompt.user(c, masked, new ArrayList<>(past.values()));
		String hash = AiPrompt.hash(userPrompt);

		// 3. 같은 입력의 성공 결과
		Map<String, Object> key = new HashMap<>();
		key.put("SAGO_NO", sagoNo);
		key.put("INPUT_HASH", hash);
		key.put("PROMPT_VER", AiPrompt.VERSION);
		Long cached = dao.selectCacheNo(key);
		if (cached != null) {
			return load(sagoNo, cached, true, user);
		}

		// 4. 일일 한도 (실패도 호출이므로 포함)
		if (dao.selectTodayCnt() >= dailyLimit) {
			throw new BizException("오늘 AI 검토 한도(" + dailyLimit + "건)를 모두 사용했습니다. 내일 다시 시도하세요.");
		}

		// 5. AI 호출 (트랜잭션 밖)
		long t0 = System.currentTimeMillis();
		AiClient.Outcome o = aiClient.review(AiPrompt.SYSTEM, userPrompt);
		long elapsed = System.currentTimeMillis() - t0;
		LOG.info("[AI] {} 결과={} 모델={} 토큰={}/{} {}ms", sagoNo, o.rsltCd(), o.modelId(), o.inTokens(), o.outTokens(), elapsed);

		// 6. 저장할 행 만들기 (인용 확인 포함)
		Map<String, Object> m = new HashMap<>();
		m.put("SAGO_NO", sagoNo);
		m.put("RSLT_CD", o.rsltCd());
		m.put("MODEL_ID", cut(o.modelId(), 50));
		m.put("PROMPT_VER", AiPrompt.VERSION);
		m.put("INPUT_HASH", hash);
		m.put("IN_TOKEN_CNT", o.inTokens());
		m.put("OUT_TOKEN_CNT", o.outTokens());
		m.put("SOYO_MS", Math.min(elapsed, 99_999_999L));
		m.put("ORYU_MSG", cut(o.errorMsg(), 500));
		m.put("session", p.get("session"));
		m.put("PGM_ID", p.get("PGM_ID"));
		List<Map<String, Object>> items = new ArrayList<>();
		if (AiClient.RSLT_OK.equals(o.rsltCd())) {
			AiReview r = o.review();
			m.put("YOYAK", cut(r.summary(), 2000));
			m.put("UIGYEON_CHOAN", cut(r.opinionDraft(), 4000));
			items = toItems(r, masked, past);
		}

		// 7. 저장 (짧은 트랜잭션)
		final List<Map<String, Object>> rows = items;
		Long no = tx.execute(s -> {
			Long n = dao.selectNewGeomtoNo();
			m.put("GEOMTO_NO", n);
			dao.insertGeomtoM(m);
			for (Map<String, Object> d : rows) {
				d.put("GEOMTO_NO", n);
				dao.insertGeomtoD(d);
			}
			return n;
		});
		return load(sagoNo, no, false, user);
	}

	/* ------------------------------------------------------------------ 내부 */

	/**
	 * 과거 사고 → 프롬프트용 (P1, P2 … 순서 유지)
	 * <pre>
	 *  - AI에는 사고번호를 보내지 않고 P1 같은 id만 보냄 → 응답의 id를 서버가 사고번호로 되돌림
	 *  - 사고 내용은 그 사고의 피보험자 이름 + 이번 사고 피보험자 이름을 모두 가리고, 길이를 잘라 비용 상한
	 * </pre>
	 */
	static Map<String, Map<String, Object>> pastForPrompt(List<Map<String, Object>> rows, String curName) {
		Map<String, Map<String, Object>> out = new java.util.LinkedHashMap<>();
		if (rows == null) {
			return out;
		}
		for (Map<String, Object> r : rows) {
			String id = "P" + (out.size() + 1);
			String t  = PiiMasker.mask(PiiMasker.mask((String) r.get("SAGO_NAEYONG"), (String) r.get("PIBOHEOMJA_NM")), curName);
			if (t != null && t.length() > PAST_TEXT_MAX) {
				t = t.substring(0, PAST_TEXT_MAX) + "…";
			}
			Map<String, Object> x = new HashMap<>(r);
			x.put("PAST_ID", id);
			x.put("MASKED_NAEYONG", t == null ? "" : t);
			out.put(id, x);
		}
		return out;
	}

	/** AI 응답 → 항목 행 (과거 사고 없이) */
	static List<Map<String, Object>> toItems(AiReview r, String maskedSource) {
		return toItems(r, maskedSource, Map.of());
	}

	/**
	 * AI 응답 → 항목 행 (구분별 최대 5개, 과거 비교 최대 3개, 인용은 원문과 대조)
	 * <pre>
	 *  과거 비교: 이번 인용은 이번 원문과, 과거 인용은 "그 과거 사고" 원문과 대조
	 *  모델이 보내지 않은 id(P9 등)를 대면 사고번호를 붙이지 않고 과거 인용은 N(확인 안 됨)
	 * </pre>
	 */
	static List<Map<String, Object>> toItems(AiReview r, String maskedSource, Map<String, Map<String, Object>> past) {
		List<Map<String, Object>> rows = new ArrayList<>();
		if (r.findings() != null) {
			r.findings().stream().limit(MAX_ITEMS).forEach(f -> {
				if (f == null || ValueUtil.isBlank(f.content())) {
					return;
				}
				Map<String, Object> d = item(rows.size() + 1, GUBUN_FINDING, f.content());
				d.put("JUNGYODO_CD", f.severity() == null ? "M" : f.severity().name());
				d.put("INYONG", ValueUtil.isBlank(f.quote()) ? null : cut(f.quote(), 1000));
				d.put("INYONG_HWAGIN_YN", QuoteVerifier.check(maskedSource, f.quote()));
				rows.add(d);
			});
		}
		addTexts(rows, GUBUN_DOCUMENT, r.requiredDocuments());
		addTexts(rows, GUBUN_QUESTION, r.questions());
		if (r.pastComparisons() != null) {
			r.pastComparisons().stream().filter(x -> x != null && !ValueUtil.isBlank(x.content())).limit(MAX_BIGYO).forEach(x -> {
				Map<String, Object> d = item(rows.size() + 1, GUBUN_BIGYO, x.content());
				d.put("JUNGYODO_CD", x.severity() == null ? "M" : x.severity().name());
				d.put("INYONG", ValueUtil.isBlank(x.quote()) ? null : cut(x.quote(), 1000));
				d.put("INYONG_HWAGIN_YN", QuoteVerifier.check(maskedSource, x.quote()));
				Map<String, Object> ps = x.pastId() == null ? null : past.get(x.pastId().trim());
				d.put("BIGYO_SAGO_NO", ps == null ? null : ps.get("SAGO_NO"));
				d.put("BIGYO_INYONG", ValueUtil.isBlank(x.pastQuote()) ? null : cut(x.pastQuote(), 1000));
				String yn = QuoteVerifier.check(ps == null ? "" : (String) ps.get("MASKED_NAEYONG"), x.pastQuote());
				d.put("BIGYO_INYONG_HWAGIN_YN", yn);
				rows.add(d);
			});
		}
		return rows;
	}

	private static void addTexts(List<Map<String, Object>> rows, String gubun, List<String> texts) {
		if (texts == null) {
			return;
		}
		texts.stream().filter(t -> !ValueUtil.isBlank(t)).limit(MAX_ITEMS)
				.forEach(t -> rows.add(item(rows.size() + 1, gubun, t)));
	}

	private static Map<String, Object> item(int seq, String gubun, String naeyong) {
		Map<String, Object> d = new HashMap<>();
		d.put("ITEM_SEQ", seq);
		d.put("GUBUN_CD", gubun);
		d.put("JUNGYODO_CD", null);
		d.put("NAEYONG", cut(naeyong, 1000));
		d.put("INYONG", null);
		d.put("INYONG_HWAGIN_YN", null);
		d.put("BIGYO_SAGO_NO", null);
		d.put("BIGYO_INYONG", null);
		d.put("BIGYO_INYONG_HWAGIN_YN", null);
		return d;
	}

	/** 검토 1건 + 항목 (항목마다 조회한 사람의 평가 MY_PYEONGGA_CD) */
	private Map<String, Object> load(String sagoNo, Long geomtoNo, boolean cacheYn, SessionUser user) {
		Map<String, Object> q = new HashMap<>();
		q.put("SAGO_NO", sagoNo);
		q.put("GEOMTO_NO", geomtoNo);
		q.put("USER_NO", user == null ? null : user.userNo());
		Map<String, Object> m = dao.selectGeomtoM(q);
		List<Map<String, Object>> d = new ArrayList<>();
		if (m != null) {
			m.put("CACHE_YN", cacheYn ? "Y" : "N");
			q.put("GEOMTO_NO", m.get("GEOMTO_NO"));
			d = dao.selectGeomtoD(q);
		}
		// 같은 증권의 과거 사고 목록 (화면 표시용: 사고 내용·이름은 빼고 내려줌)
		List<Map<String, Object>> pastList = new ArrayList<>();
		for (Map<String, Object> x : dao.selectPastSago(q)) {
			x.remove("SAGO_NAEYONG");
			x.remove("PIBOHEOMJA_NM");
			pastList.add(x);
		}
		Map<String, Object> res = new HashMap<>();
		res.put("M", m);
		res.put("D", d);
		res.put("P", pastList);
		return res;
	}

	/** 조회 권한: 담당 사정사, 관리자 */
	private static boolean canView(SessionUser user, Map<String, Object> owner) {
		if (user == null) {
			return false;
		}
		return user.hasGwonhan(SessionUser.GWONHAN_ADMIN)
				|| (user.hasGwonhan(SessionUser.GWONHAN_SAJEONGSA) && user.userNo().equals(owner.get("DAMDANG_NO")));
	}

	private static Long toNumber(Object v, String nm) {
		if (ValueUtil.isBlank(v)) {
			throw new BizException(nm + " 은(는) 필수입력항목입니다.");
		}
		try {
			return new java.math.BigDecimal(v.toString().trim()).longValueExact();
		} catch (ArithmeticException | NumberFormatException e) {
			throw new BizException(nm + " 형식이 올바르지 않습니다.");
		}
	}

	private static String sagoNo(Map<String, Object> p) {
		Object v = p.get("SAGO_NO");
		if (ValueUtil.isBlank(v)) {
			throw new BizException("사고번호 은(는) 필수입력항목입니다.");
		}
		return v.toString().trim();
	}

	/** Oracle VARCHAR2는 바이트 기준 → UTF-8 바이트로 자름 (글자 중간에서 끊지 않음) */
	static String cut(String s, int maxBytes) {
		if (s == null) {
			return null;
		}
		if (s.getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
			return s;
		}
		StringBuilder sb = new StringBuilder();
		int bytes = 0;
		for (int i = 0; i < s.length(); ) {
			int cp = s.codePointAt(i);
			int len = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
			if (bytes + len + 3 > maxBytes) {
				break;
			}
			sb.appendCodePoint(cp);
			bytes += len;
			i += Character.charCount(cp);
		}
		return sb.append("…").toString();
	}
}
