// SPDX-FileCopyrightText: 2026 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.application.config;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.filter.ShallowEtagHeaderFilter;
import se.digg.wallet.gateway.api.v0.ClientUtilsApi;
import se.digg.wallet.gateway.application.filter.ClientContextMdcFilter;
import se.digg.wallet.gateway.application.filter.MaintenanceFilter;
import se.digg.wallet.gateway.application.filter.TracingResponseFilter;

@Configuration
public class FilterConfig {

  private static final int CLIENT_CONTEXT_MDC_ORDER = Ordered.HIGHEST_PRECEDENCE;
  private static final int TRACING_RESPONSE_ORDER = CLIENT_CONTEXT_MDC_ORDER + 5;
  private static final int MAINTENANCE_ORDER = CLIENT_CONTEXT_MDC_ORDER + 10;
  private static final int CLIENT_CONFIG_ETAG_ORDER = Ordered.LOWEST_PRECEDENCE;

  @Bean
  public FilterRegistrationBean<ClientContextMdcFilter> clientContextMdcFilterRegistration() {
    var registration = new FilterRegistrationBean<>(new ClientContextMdcFilter());
    registration.setOrder(CLIENT_CONTEXT_MDC_ORDER);
    return registration;
  }

  @Bean
  public FilterRegistrationBean<TracingResponseFilter> tracingResponseFilterRegistration() {
    var registration = new FilterRegistrationBean<>(new TracingResponseFilter());
    registration.setOrder(TRACING_RESPONSE_ORDER);
    return registration;
  }

  @Bean
  public FilterRegistrationBean<MaintenanceFilter> maintenanceFilterRegistration(
      MaintenanceFilter filter) {
    var registration = new FilterRegistrationBean<>(filter);
    registration.setOrder(MAINTENANCE_ORDER);
    return registration;
  }

  /**
   * Lets clients revalidate the client config cheaply: a request with a matching If-None-Match gets
   * an empty 304. Runs after Spring Security, so unauthorized requests are still rejected.
   */
  @Bean
  public FilterRegistrationBean<ShallowEtagHeaderFilter> clientConfigEtagFilter() {
    var registration = new FilterRegistrationBean<>(new ShallowEtagHeaderFilter());
    registration.addUrlPatterns(ClientUtilsApi.PATH_GET_CLIENT_CONFIG);
    registration.setOrder(CLIENT_CONFIG_ETAG_ORDER);
    return registration;
  }
}
