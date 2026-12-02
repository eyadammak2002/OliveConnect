package oliveconnectBE;

import com.datastax.oss.driver.api.core.CqlSession;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class OliveconnectBeApplicationTests {

	@MockitoBean
	CqlSession cqlSession;

	@Test
	void contextLoads() {
	}

}
