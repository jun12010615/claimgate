package cg.cmmn.interceptor;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.HandlerInterceptor;

import cg.cmmn.log.AccessLogContext;
import cg.cmmn.log.service.JeopsokLogService;
import cg.cmmn.log.service.impl.JeopsokLogServiceImpl;
import cg.cmmn.nexacro.NxDataset;
import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxPlatformData;
import cg.cmmn.session.SessionUser;
import cg.cmmn.session.SessionUtil;

/**
 * <pre>
 * @title   개인정보 접속기록 인터셉터
 * @desc    업무 화면 URL(/{화면ID}/xxx.do) 요청이 끝나면 한 건씩 기록한다.
 *          누가(사번) · 언제 · 어디서(IP) · 어떤 화면 · 무엇을(조회/변경/AI) · 누구의 정보를(사고번호·사번) · 몇 건 · 결과
 * </pre>
 *
 * 설계 포인트
 * <ul>
 *   <li><b>AuthInterceptor보다 먼저</b> 등록한다. Spring은 preHandle이 true였던 인터셉터의 afterCompletion만 부르므로,
 *       뒤의 AuthInterceptor가 권한 없음으로 막아도 이 인터셉터의 afterCompletion은 불린다 → <b>차단된 시도도 기록</b></li>
 *   <li>컨트롤러를 고치지 않는다. NxRequest·NxResponse가 요청/응답 데이터를 요청 속성에 남기고({@link AccessLogContext}) 여기서 꺼낸다</li>
 *   <li>기록은 업무와 별도 트랜잭션. 기록에 실패해도 이미 끝난 업무 응답에는 영향을 주지 않고 ERROR 로그를 남긴다 (운영에서는 경보 대상)</li>
 *   <li>비밀번호 같은 값은 기록하지 않고, 이름·연락처 같은 조건 값은 마스킹한다 (접속기록 자체가 개인정보 유출 통로가 되면 안 됨)</li>
 *   <li><b>기록 대상 = 개인정보를 실제로 다룬 요청</b> ({@link #shouldLog}). 화면을 열 때마다 나가는 콤보·빈 조회까지 남기면
 *       기록이 의미 없이 불어나고, 점검할 때 정작 봐야 할 기록이 묻힌다</li>
 * </ul>
 */
public class JeopsokLogInterceptor implements HandlerInterceptor {

	private static final Logger LOGGER = LoggerFactory.getLogger(JeopsokLogInterceptor.class);

	private static final Pattern PGM_URL = Pattern.compile("^/([a-z]{2}\\d{2}_\\d{3}_t)/([A-Za-z]+)\\.do$");

	private static final String START = JeopsokLogInterceptor.class.getName() + ".START";

	/** 정보주체를 가리키는 키 (요청·응답에서 모음) */
	private static final String[] DAESANG_KEYS = {"SAGO_NO", "USER_NO"};

	/** 기록하지 않는 요청 변수 */
	private static final Set<String> SKIP_VARS = Set.of("PGM_ID", "MENU_ID", "IDEM_KEY");

	private static final int MAX_DAESANG = 20;

	/** 결과와 무관하게 항상 기록하는 화면: 접속기록 조회 (감시하는 사람의 열람도 감시 대상) */
	private static final Set<String> ALWAYS_LOG_PGM = Set.of("cm01_002_t");

	@Resource(name = "jeopsokLogService")
	private JeopsokLogService jeopsokLogService;

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		request.setAttribute(START, System.currentTimeMillis());
		return true;
	}

	@Override
	public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
		try {
			String path = request.getRequestURI().substring(request.getContextPath().length());
			Matcher m = PGM_URL.matcher(path);
			SessionUser user = SessionUtil.getUser(request);
			if (!m.matches() || user == null) {
				return;   // 업무 화면이 아니거나, 세션이 없어 누구인지 모르는 요청 (세션 만료 응답)
			}
			NxPlatformData req = (NxPlatformData) request.getAttribute(AccessLogContext.REQ_DATA);
			NxPlatformData res = (NxPlatformData) request.getAttribute(AccessLogContext.RES_DATA);

			Map<String, Object> log = new LinkedHashMap<>();
			log.put("USER_NO", user.userNo());
			log.put("PGM_ID", m.group(1));
			log.put("REQ_URL", JeopsokLogServiceImpl.cutBytes(path, 200));
			log.put("SUHAENG_GB", suhaengGb(m.group(2)));
			log.put("JOHOE_JOGEON", JeopsokLogServiceImpl.cutBytes(jogeon(req), 1000));
			log.put("DAESANG_INFO", JeopsokLogServiceImpl.cutBytes(daesang(req, res, user), 1000));
			log.put("RSLT_CNT", res == null ? null : rowCount(res));
			log.put("RSLT_CD", Boolean.TRUE.equals(request.getAttribute(AccessLogContext.BLOCKED)) ? Integer.valueOf(AccessLogContext.RSLT_BLOCKED)
					: res == null ? (ex == null ? null : Integer.valueOf(NxErrorCode.SYSTEM_ERROR)) : errorCode(res));
			log.put("CLIENT_IP", request.getRemoteAddr());
			Object start = request.getAttribute(START);
			log.put("CHURI_MS", start == null ? null : System.currentTimeMillis() - (Long) start);

			if (!shouldLog(m.group(1), m.group(2), (String) log.get("SUHAENG_GB"), (Integer) log.get("RSLT_CD"),
					log.get("DAESANG_INFO") != null, hasPersonalCondition(req))) {
				return;
			}
			jeopsokLogService.insertJeopsokLog(log);
		} catch (Exception e) {
			LOGGER.error("접속기록 저장 실패: url={}", request.getRequestURI(), e);
		}
	}

	/**
	 * 기록할지 판단.
	 * <pre>
	 *   항상 기록 : 변경(W)·AI 요청(A) / 차단·오류(결과 코드 0이 아님) / 접속기록 조회 화면
	 *   조회(R)   : 정보주체(사고번호·사번)가 응답·요청에 있거나, 이름·연락처 등 개인정보로 검색했을 때만
	 *               (0건이어도 "홍길동으로 검색"한 사실은 남김)
	 *   기록 안 함: 콤보·코드 목록(select*Cbo), 정보주체 없는 정상 조회
	 * </pre>
	 */
	static boolean shouldLog(String pgmId, String method, String suhaengGb, Integer rsltCd, boolean hasDaesang, boolean personalCond) {
		if (!"R".equals(suhaengGb) || (rsltCd != null && rsltCd != 0)) {
			return true;
		}
		if (method.endsWith("Cbo")) {
			return false;
		}
		return ALWAYS_LOG_PGM.contains(pgmId) || hasDaesang || personalCond;
	}

	/** 요청 변수에 이름·연락처 같은 개인정보 검색 조건이 있는지 */
	static boolean hasPersonalCondition(NxPlatformData req) {
		if (req == null) {
			return false;
		}
		for (Map.Entry<String, String> e : req.getVariables().entrySet()) {
			if (e.getValue() != null && !e.getValue().isEmpty() && isPersonalKey(e.getKey())) {
				return true;
			}
		}
		return false;
	}

	/** 메서드 이름 규칙으로 수행 구분: select* 조회 / request* AI 요청 / download* 파일 다운로드 / 그 외(save* 등) 변경 */
	static String suhaengGb(String method) {
		if (method.startsWith("select")) {
			return "R";
		}
		if (method.startsWith("download")) {
			return "D";   // 개인정보가 담긴 서류가 PC로 나가는 것 → 조회보다 무겁게 보고 항상 기록
		}
		if (method.startsWith("request")) {
			return "A";
		}
		return "W";
	}

	/** 요청 조건: 변수(마스킹·비밀번호 제외) + Dataset 행 수 요약 */
	static String jogeon(NxPlatformData req) {
		if (req == null) {
			return null;
		}
		StringBuilder sb = new StringBuilder();
		for (Map.Entry<String, String> e : req.getVariables().entrySet()) {
			String key = e.getKey();
			String val = e.getValue();
			if (SKIP_VARS.contains(key) || val == null || val.isEmpty() || isSecret(key)) {
				continue;
			}
			append(sb, key + "=" + mask(key, val));
		}
		for (NxDataset ds : req.getDatasets().values()) {
			Map<String, Integer> cnt = new LinkedHashMap<>();
			for (NxDataset.Row row : ds.getRows()) {
				cnt.merge(row.getType().getCode(), 1, Integer::sum);
			}
			append(sb, ds.getId() + " " + ds.getRows().size() + "행" + (cnt.isEmpty() ? "" : cnt.toString()));
		}
		return sb.length() == 0 ? null : sb.toString();
	}

	/** 처리한 정보주체: 요청·응답에 나온 사고번호·사번 (본인 사번 제외), 최대 20개 + 외 N건 */
	static String daesang(NxPlatformData req, NxPlatformData res, SessionUser user) {
		Set<String> ids = new LinkedHashSet<>();
		for (NxPlatformData pd : new NxPlatformData[] {req, res}) {
			if (pd == null) {
				continue;
			}
			for (String key : DAESANG_KEYS) {
				add(ids, pd.getVariable(key), user);
			}
			for (NxDataset ds : pd.getDatasets().values()) {
				for (NxDataset.Row row : ds.getRows()) {
					for (String key : DAESANG_KEYS) {
						add(ids, row.get(key), user);
					}
				}
			}
		}
		if (ids.isEmpty()) {
			return null;
		}
		StringBuilder sb = new StringBuilder();
		int i = 0;
		for (String id : ids) {
			if (i++ == MAX_DAESANG) {
				break;
			}
			append(sb, id);
		}
		if (ids.size() > MAX_DAESANG) {
			sb.append(" 외 ").append(ids.size() - MAX_DAESANG).append("건");
		}
		return sb.toString();
	}

	private static void add(Set<String> ids, Object v, SessionUser user) {
		if (v != null && !v.toString().isBlank() && !v.toString().equals(user.userNo())) {
			ids.add(v.toString().trim());
		}
	}

	static int rowCount(NxPlatformData res) {
		int n = 0;
		for (NxDataset ds : res.getDatasets().values()) {
			n += ds.getRows().size();
		}
		return n;
	}

	private static Integer errorCode(NxPlatformData res) {
		try {
			return Integer.valueOf(res.getVariable(NxErrorCode.ERROR_CODE));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static boolean isSecret(String key) {
		String k = key.toUpperCase(Locale.ROOT);
		return k.contains("PASSWORD") || k.contains("PW") || k.contains("TOKEN");
	}

	/** 이름(_NM)·연락처(TEL)·주민번호·계좌·이메일은 첫 글자만 남김 */
	static String mask(String key, String val) {
		boolean personal = isPersonalKey(key);
		if (!personal || val.length() <= 1) {
			return personal ? "*" : val;
		}
		return val.charAt(0) + "*".repeat(val.length() - 1);
	}

	private static boolean isPersonalKey(String key) {
		String k = key.toUpperCase(Locale.ROOT);
		return k.endsWith("_NM") || k.contains("TEL") || k.contains("JUMIN")
				|| k.contains("GYEJWA") || k.contains("EMAIL") || k.equals("SEARCH");
	}

	private static void append(StringBuilder sb, String s) {
		if (sb.length() > 0) {
			sb.append(", ");
		}
		sb.append(s);
	}
}
