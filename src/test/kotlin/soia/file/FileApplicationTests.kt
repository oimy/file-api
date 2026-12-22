package soia.file

import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest

@SpringBootTest(properties = ["storage.root-path=./build/test-storage", "upload.key=test-upload-key"])
class FileApplicationTests {

	@Test
	fun contextLoads() {
	}

}
