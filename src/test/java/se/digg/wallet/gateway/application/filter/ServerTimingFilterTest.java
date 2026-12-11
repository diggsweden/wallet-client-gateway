// SPDX-FileCopyrightText: 2026 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.application.filter;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import se.digg.wallet.gateway.application.controller.util.WithSpanContext;

class ServerTimingFilterTest {

  private final ServerTimingFilter filter = new ServerTimingFilter();

  @Test
  @WithSpanContext(sampled = false)
  void adds_current_trace_id_before_response_commit_and_preserves_existing_metrics()
      throws Exception {
    var response = new MockHttpServletResponse();
    response.addHeader("Server-Timing", "cache;dur=2");

    filter.doFilter(new MockHttpServletRequest(), response, (request, downstreamResponse) -> {
      assertThat(response.getHeaders("Server-Timing")).containsExactly(
          "cache;dur=2",
          "trace-id;desc=\"%s\"".formatted(WithSpanContext.DEFAULT_TRACE_ID));
      downstreamResponse.flushBuffer();
    });

    assertThat(response.isCommitted()).isTrue();
  }

  @Test
  void continues_without_adding_a_header_when_there_is_no_current_span() throws Exception {
    var response = new MockHttpServletResponse();

    filter.doFilter(new MockHttpServletRequest(), response,
        (request, downstreamResponse) -> downstreamResponse.flushBuffer());

    assertThat(response.isCommitted()).isTrue();
    assertThat(response.getHeader("Server-Timing")).isNull();
  }
}
