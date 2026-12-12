package cg.cmmn.nexacro;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;

import cg.cmmn.log.AccessLogContext;
import cg.cmmn.session.SessionUser;
import cg.cmmn.session.SessionUtil;

/**
 * <pre>
 * @title   넥사크로 요청 래퍼
 * @desc    Controller에서 쓰는 방식은 X-API 기반 공통 클래스와 동일하게 맞춤:
 *            NxRequest nxReq = new NxRequest();
 *            nxReq.receivePlatformData(request);
 *            Map map = nxReq.getVariable();
 *            List&lt;Map&lt;String, Object&gt;&gt; rows = nxReq.getDS("dsMain");
 * </pre>
 *
 * 세션 주입 규칙 (보안)
 * <ul>
 *   <li>getVariable(), getDS()가 돌려주는 모든 Map에 "session" 키로 세션 사용자 정보를 넣는다</li>
 *   <li>클라이언트가 "session" 이름의 값을 보내도 서버 값으로 덮어쓴다</li>
 *   <li>→ 매퍼에서 사용자 식별은 항상 {@code #{session.USER_NO}}</li>
 * </ul>
 */
public class NxRequest {

	/** 요청 본문 최대 크기 (넘으면 파싱하지 않음) */
	public static final int MAX_BODY_BYTES = 10 * 1024 * 1024;

	public static final String SESSION_KEY = "session";

	private NxPlatformData data = new NxPlatformData();
	private SessionUser user;

	public void receivePlatformData(HttpServletRequest request) throws IOException {
		long len = request.getContentLengthLong();
		if (len > MAX_BODY_BYTES) {
			throw new NxProtocolException("요청 크기 초과: " + len);
		}
		this.user = SessionUtil.getUser(request);
		if (len == 0) {
			return;
		}
		try (InputStream in = new LimitedInputStream(request.getInputStream(), MAX_BODY_BYTES)) {
			this.data = NxXmlReader.read(in);
		}
		AccessLogContext.request(request, this.data);   // 접속기록용 (요청 조건·정보주체)
	}

	/**
	 * 폼 파라미터로 받기 (첨부 업로드 multipart / 다운로드 form POST).
	 * 넥사크로의 FileUpTransfer·FileDownTransfer는 XML이 아니라 폼 필드로 보낸다 → 같은 NxRequest로 받아
	 * 세션 주입(getVariable의 session)·접속기록(AccessLogContext)이 XML 통신과 똑같이 동작하게 한다
	 */
	public void receiveFormData(HttpServletRequest request) {
		this.user = SessionUtil.getUser(request);
		NxPlatformData pd = new NxPlatformData();
		for (Map.Entry<String, String[]> e : request.getParameterMap().entrySet()) {
			if (e.getValue() != null && e.getValue().length > 0) {
				pd.setVariable(e.getKey(), e.getValue()[0]);
			}
		}
		this.data = pd;
		AccessLogContext.request(request, this.data);
	}

	/** 테스트·내부용 */
	public void setPlatformData(NxPlatformData data, SessionUser user) {
		this.data = data;
		this.user = user;
	}

	public SessionUser getUser() {
		return user;
	}

	/** 요청 변수 1개 (없으면 null) */
	public String getString(String id) {
		return data.getVariable(id);
	}

	/** 요청 변수 전체 + session */
	public Map<String, Object> getVariable() {
		Map<String, Object> map = new LinkedHashMap<>(data.getVariables());
		map.put(SESSION_KEY, sessionMap());
		return map;
	}

	/**
	 * Dataset 행 목록. 각 행 = 컬럼값 + _ROWTYPE(I/U/D/N) + _ORG(UPDATE 원본) + session + PGM_ID.
	 * 해당 Dataset이 요청에 없으면 빈 목록.
	 */
	public List<Map<String, Object>> getDS(String id) {
		NxDataset ds = data.getDataset(id);
		if (ds == null) {
			return Collections.emptyList();
		}
		Map<String, Object> session = sessionMap();
		String pgmId = data.getVariable("PGM_ID");

		List<Map<String, Object>> rows = new ArrayList<>();
		for (Map<String, Object> row : ds.toRowMaps()) {
			row.put(SESSION_KEY, session);
			row.put("PGM_ID", pgmId);
			rows.add(row);
		}
		return rows;
	}

	private Map<String, Object> sessionMap() {
		return user == null ? Collections.emptyMap() : Collections.unmodifiableMap(user.toMap());
	}

	/** 지정 크기 이상 읽으면 예외 (Content-Length 없이 보내는 경우 대비) */
	static final class LimitedInputStream extends FilterInputStream {

		private final long limit;
		private long count;

		LimitedInputStream(InputStream in, long limit) {
			super(in);
			this.limit = limit;
		}

		@Override
		public int read() throws IOException {
			int b = super.read();
			if (b >= 0) {
				check(1);
			}
			return b;
		}

		@Override
		public int read(byte[] b, int off, int len) throws IOException {
			int n = super.read(b, off, len);
			if (n > 0) {
				check(n);
			}
			return n;
		}

		private void check(int n) {
			count += n;
			if (count > limit) {
				throw new NxProtocolException("요청 크기 초과");
			}
		}
	}
}
