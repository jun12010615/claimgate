package cg.test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.ContextHierarchy;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxPlatformData;
import cg.cmmn.nexacro.NxXmlReader;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 통합 테스트 공통: 실제 설정 파일(context-*.xml, dispatcher-servlet.xml) + H2.
 * 넥사크로 클라이언트가 보내는 것과 같은 XML을 만들어 MockMvc로 호출한다.
 * 각 테스트는 트랜잭션 롤백으로 서로 영향을 주지 않는다.
 */
@ExtendWith(SpringExtension.class)
@WebAppConfiguration("src/main/webapp")
@ContextHierarchy({
	@ContextConfiguration(name = "root", locations = {
		  "classpath:spring/context-common.xml"
		, "classpath:spring/context-mybatis.xml"
		, "classpath:spring/context-transaction.xml"
		, "classpath:spring/test-datasource.xml"
	}),
	@ContextConfiguration(name = "web", locations = "file:src/main/webapp/WEB-INF/dispatcher-servlet.xml")
})
public abstract class NxTestSupport {

	@Autowired
	private WebApplicationContext wac;

	@Autowired
	protected JdbcTemplate jdbc;

	protected MockMvc mvc;

	/** 테스트마다 스키마를 새로 만든다 (운영 DDL/시드 그대로). 서비스 트랜잭션은 실제로 커밋/롤백된다 */
	@BeforeEach
	void resetDbAndMvc() {
		jdbc.execute("DROP ALL OBJECTS");
		ResourceDatabasePopulator populator = new ResourceDatabasePopulator(
				new FileSystemResource("../db/01_ddl.sql"),
				new FileSystemResource("../db/02_seed.sql"));
		populator.setSqlScriptEncoding("UTF-8");
		populator.execute(jdbc.getDataSource());

		mvc = MockMvcBuilders.webAppContextSetup(wac).build();
	}

	/**
	 * 넥사크로 요청 XML 생성 (Parameters + Dataset 1개).
	 * rows의 각 Map에 "_ROWTYPE"(I/U/D)을 넣으면 Row type으로 쓴다. 숫자 값은 BIGDECIMAL 컬럼.
	 */
	protected static String nxDataset(String dsId, List<Map<String, Object>> rows, String... keyValues) {
		Set<String> cols = new LinkedHashSet<>();
		Map<String, String> types = new LinkedHashMap<>();
		for (Map<String, Object> r : rows) {
			r.forEach((k, v) -> {
				if (!k.startsWith("_")) {
					cols.add(k);
					if (v instanceof Number) {
						types.put(k, "BIGDECIMAL");
					}
				}
			});
		}
		StringBuilder sb = new StringBuilder(nxParams(keyValues).replace("</Root>", ""));
		sb.append("<Dataset id=\"").append(dsId).append("\"><ColumnInfo>");
		for (String c : cols) {
			sb.append("<Column id=\"").append(c).append("\" type=\"").append(types.getOrDefault(c, "STRING")).append("\" size=\"256\"/>");
		}
		sb.append("</ColumnInfo><Rows>");
		for (Map<String, Object> r : rows) {
			Object type = r.get("_ROWTYPE");
			String attr = "I".equals(type) ? "insert" : "U".equals(type) ? "update" : "D".equals(type) ? "delete" : null;
			sb.append(attr == null ? "<Row>" : "<Row type=\"" + attr + "\">");
			for (String c : cols) {
				Object v = r.get(c);
				if (v != null) {
					sb.append("<Col id=\"").append(c).append("\">").append(escape(v.toString())).append("</Col>");
				}
			}
			sb.append("</Row>");
		}
		return sb.append("</Rows></Dataset></Root>").toString();
	}

	/** 가변 Map (테스트 행 작성용) */
	protected static Map<String, Object> row(Object... keyValues) {
		Map<String, Object> m = new LinkedHashMap<>();
		for (int i = 0; i < keyValues.length; i += 2) {
			m.put((String) keyValues[i], keyValues[i + 1]);
		}
		return m;
	}

	private static String escape(String s) {
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	/** 넥사크로 요청 XML 생성 (Parameters만) */
	protected static String nxParams(String... keyValues) {
		Map<String, String> m = new LinkedHashMap<>();
		for (int i = 0; i < keyValues.length; i += 2) {
			m.put(keyValues[i], keyValues[i + 1]);
		}
		StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
				.append("<Root xmlns=\"http://www.nexacroplatform.com/platform/dataset\"><Parameters>");
		m.forEach((k, v) -> sb.append("<Parameter id=\"").append(k).append("\">").append(v).append("</Parameter>"));
		return sb.append("</Parameters></Root>").toString();
	}

	/** 호출 결과: 응답 데이터 + 호출 후 세션 (로그인은 세션을 새로 발급하므로 호출 후 세션을 써야 함) */
	protected record NxResult(NxPlatformData data, MockHttpSession session) {
	}

	/** POST 호출 후 응답 XML 파싱 */
	protected NxResult exchange(String url, String body, MockHttpSession session) throws Exception {
		MvcResult result = mvc.perform(post(url)
						.session(session)
						.contentType("text/xml")
						.content(body.getBytes(StandardCharsets.UTF_8)))
				.andReturn();
		MockHttpServletResponse res = result.getResponse();
		NxPlatformData pd = NxXmlReader.read(new ByteArrayInputStream(res.getContentAsByteArray()));
		return new NxResult(pd, (MockHttpSession) result.getRequest().getSession(false));
	}

	protected NxPlatformData call(String url, String body, MockHttpSession session) throws Exception {
		return exchange(url, body, session).data();
	}

	/** 로그인한 세션을 만들어 돌려줌 */
	protected MockHttpSession login(String userNo) throws Exception {
		NxResult r = exchange("/login/login.do", nxParams("USER_NO", userNo, "PASSWORD", "1234"), new MockHttpSession());
		if (errorCode(r.data()) != NxErrorCode.OK) {
			throw new IllegalStateException("로그인 실패: " + errorMsg(r.data()));
		}
		return r.session();
	}

	protected static int errorCode(NxPlatformData pd) {
		return Integer.parseInt(pd.getVariable(NxErrorCode.ERROR_CODE));
	}

	protected static String errorMsg(NxPlatformData pd) {
		return pd.getVariable(NxErrorCode.ERROR_MSG);
	}

	protected static List<Map<String, Object>> rows(NxPlatformData pd, String dsId) {
		return pd.getDataset(dsId).toRowMaps();
	}
}
