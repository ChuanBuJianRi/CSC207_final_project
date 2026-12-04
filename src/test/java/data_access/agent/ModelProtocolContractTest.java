package data_access.agent;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import use_case.agent.OpenAiResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelProtocolContractTest {
    static Stream<Arguments> protocols() {
        return Stream.of(
                Arguments.of(new OpenAiProtocol(),
                        "{\"choices\":[{\"message\":{\"content\":\"Hello\"}}]}",
                        "data: {\"choices\":[{\"delta\":{\"content\":\"Hello\"}}]}\n\ndata: [DONE]\n",
                        "{\"choices\":[{\"message\":{\"tool_calls\":[{\"id\":\"c\",\"function\":"
                                + "{\"name\":\"read_note\",\"arguments\":\"{}\"}}]}}]}"),
                Arguments.of(new GeminiProtocol(),
                        "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Hello\"}]}}]}",
                        "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Hello\"}]}}]}\n",
                        "{\"candidates\":[{\"content\":{\"parts\":[{\"functionCall\":"
                                + "{\"name\":\"read_note\",\"args\":{}}}]}}]}"),
                Arguments.of(new ClaudeProtocol(),
                        "{\"content\":[{\"type\":\"text\",\"text\":\"Hello\"}]}",
                        "data: {\"type\":\"content_block_start\",\"index\":0,\"content_block\":"
                                + "{\"type\":\"text\",\"text\":\"Hello\"}}\n"
                                + "data: {\"type\":\"message_stop\"}\n",
                        "{\"content\":[{\"type\":\"tool_use\",\"id\":\"c\","
                                + "\"name\":\"read_note\",\"input\":{}}]}"));
    }

    @ParameterizedTest
    @MethodSource("protocols")
    void decodersAreSubstitutableAndDoNotRetainRequestState(ModelProtocol protocol, String json,
                                                           String stream, String toolJson) throws Exception {
        for (int attempt = 0; attempt < 2; attempt++) {
            assertEquals("Hello", protocol.decode(json).getContent());
            List<String> chunks = new ArrayList<>();
            try (BufferedReader reader = new BufferedReader(new StringReader(stream))) {
                OpenAiResponse response = protocol.decodeStream(reader, chunks::add);
                assertTrue(response.isSuccess());
                assertEquals("Hello", response.getContent());
                assertEquals(response.getContent(), String.join("", chunks));
            }
            OpenAiResponse tool = protocol.decode(toolJson);
            assertTrue(tool.isSuccess());
            assertTrue(tool.hasToolCalls());
            assertEquals("read_note", tool.getToolCalls().get(0).getName());
            assertEquals("{}", tool.getToolCalls().get(0).getArgumentsJson());
        }
    }

    @ParameterizedTest
    @MethodSource("protocols")
    void malformedAndEmptyResponsesFailConsistently(ModelProtocol protocol, String json,
                                                   String stream, String toolJson) throws Exception {
        assertFalse(protocol.decode("not json").isSuccess());
        assertFalse(protocol.decode("{}").isSuccess());
        try (BufferedReader reader = new BufferedReader(new StringReader("data: {broken\n"))) {
            assertFalse(protocol.decodeStream(reader, chunk -> { }).isSuccess());
        }
        try (BufferedReader reader = new BufferedReader(new StringReader(""))) {
            assertFalse(protocol.decodeStream(reader, chunk -> { }).isSuccess());
        }
    }

    @ParameterizedTest
    @MethodSource("protocols")
    void serviceStreamErrorsDoNotBecomeSuccess(ModelProtocol protocol, String json,
                                             String stream, String toolJson) throws Exception {
        String error = "data: {\"type\":\"error\",\"error\":{\"message\":\"Unavailable\"}}\n";
        try (BufferedReader reader = new BufferedReader(new StringReader(error))) {
            OpenAiResponse response = protocol.decodeStream(reader, chunk -> { });
            assertFalse(response.isSuccess());
            assertEquals("Unavailable", response.getErrorMessage());
        }
    }
}
