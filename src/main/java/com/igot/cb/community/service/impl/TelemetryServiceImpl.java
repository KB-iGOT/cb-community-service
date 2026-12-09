package com.igot.cb.community.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.igot.cb.authentication.util.AccessTokenValidator;
import com.igot.cb.community.kafka.producer.Producer;
import com.igot.cb.community.service.TelemetryService;
import com.igot.cb.pores.elasticsearch.dto.SearchCriteria;
import com.igot.cb.pores.elasticsearch.dto.SearchResult;
import com.igot.cb.pores.util.ApiResponse;
import com.igot.cb.pores.util.CbServerProperties;
import com.igot.cb.pores.util.Constants;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Builds Sunbird V3 telemetry events and pushes them to the telemetry raw topic.
 */
@Service
@Slf4j
public class TelemetryServiceImpl implements TelemetryService {

  private static final String SEARCH_EID = "SEARCH";
  private static final String EVENT_VERSION = "3.0";
  private static final String ACTOR_TYPE_USER = "User";
  private static final String ACTOR_TYPE_SYSTEM = "System";

  private final Producer producer;
  private final CbServerProperties cbServerProperties;
  private final AccessTokenValidator accessTokenValidator;

  @Autowired
  public TelemetryServiceImpl(Producer producer, CbServerProperties cbServerProperties,
      AccessTokenValidator accessTokenValidator) {
    this.producer = producer;
    this.cbServerProperties = cbServerProperties;
    this.accessTokenValidator = accessTokenValidator;
  }

  /**
   * Pushes a SEARCH event for a successful community search. Telemetry failures are logged and
   * never affect the search response.
   */
  @Override
  public void pushSearchEvent(SearchCriteria searchCriteria, ApiResponse response, String authToken,
      String channel) {
    try {
      if (StringUtils.isBlank(cbServerProperties.getTelemetryRawTopic()) || response == null
          || response.getResponseCode() != HttpStatus.OK
          || !(response.getResult().get(Constants.SEARCH_RESULTS) instanceof SearchResult)) {
        return;
      }
      SearchResult searchResult = (SearchResult) response.getResult().get(Constants.SEARCH_RESULTS);
      producer.push(cbServerProperties.getTelemetryRawTopic(),
          buildSearchEvent(searchCriteria, searchResult, getUserId(authToken), channel));
    } catch (Exception e) {
      log.error("TelemetryServiceImpl::pushSearchEvent: failed to push search telemetry", e);
    }
  }

  Map<String, Object> buildSearchEvent(SearchCriteria searchCriteria, SearchResult searchResult,
      String userId, String channel) {
    long ets = System.currentTimeMillis();
    Map<String, Object> actor = new HashMap<>();
    actor.put(Constants.ID, StringUtils.isNotBlank(userId) ? userId : cbServerProperties.getTelemetryPdataId());
    actor.put(Constants.TYPE, StringUtils.isNotBlank(userId) ? ACTOR_TYPE_USER : ACTOR_TYPE_SYSTEM);

    Map<String, Object> pdata = new HashMap<>();
    pdata.put(Constants.ID, cbServerProperties.getTelemetryPdataId());
    pdata.put("pid", cbServerProperties.getTelemetryPdataPid());
    pdata.put("ver", cbServerProperties.getTelemetryPdataVer());

    Map<String, Object> context = new HashMap<>();
    context.put("channel", StringUtils.isNotBlank(channel) ? channel : cbServerProperties.getTelemetryDefaultChannel());
    context.put("pdata", pdata);
    context.put("env", cbServerProperties.getTelemetryEnv());
    List<Map<String, Object>> cdata = getCdata(searchCriteria.getCdata());
    if (!cdata.isEmpty()) {
      context.put("cdata", cdata);
    }

    Map<String, Object> sort = new HashMap<>();
    if (StringUtils.isNotBlank(searchCriteria.getOrderBy())) {
      sort.put(searchCriteria.getOrderBy(), searchCriteria.getOrderDirection());
    }
    Map<String, Object> edata = new HashMap<>();
    edata.put(Constants.TYPE, Constants.COMMUNITY);
    edata.put("query", StringUtils.defaultString(searchCriteria.getSearchString()));
    edata.put("filters", new HashMap<>());
    edata.put("sort", sort);
    edata.put("size", searchResult.getTotalCount());
    edata.put("topn", getTopN(searchResult.getData()));

    Map<String, Object> event = new HashMap<>();
    event.put("eid", SEARCH_EID);
    event.put("ets", ets);
    event.put("ver", EVENT_VERSION);
    event.put("mid", "COMMUNITY." + ets + "." + UUID.randomUUID());
    event.put("actor", actor);
    event.put("context", context);
    event.put("edata", edata);
    event.put("syncts", ets);
    return event;
  }

  private String getUserId(String authToken) {
    if (StringUtils.isBlank(authToken)) {
      return null;
    }
    String userId = accessTokenValidator.verifyUserToken(authToken);
    return Constants.UNAUTHORIZED.equalsIgnoreCase(userId) ? null : userId;
  }

  // Accepts cdata as a single {id, type} object or a list of them; entries without both id and type are dropped.
  static List<Map<String, Object>> getCdata(Object cdataObj) {
    List<Object> entries = new ArrayList<>();
    if (cdataObj instanceof List<?> list) {
      entries.addAll(list);
    } else if (cdataObj instanceof Map) {
      entries.add(cdataObj);
    }
    List<Map<String, Object>> cdata = new ArrayList<>();
    for (Object entry : entries) {
      if (entry instanceof Map<?, ?> map && isNotBlankString(map.get(Constants.ID))
          && isNotBlankString(map.get(Constants.TYPE))) {
        Map<String, Object> item = new HashMap<>();
        item.put(Constants.ID, map.get(Constants.ID));
        item.put(Constants.TYPE, map.get(Constants.TYPE));
        cdata.add(item);
      }
    }
    return cdata;
  }

  private static boolean isNotBlankString(Object value) {
    return value instanceof String text && StringUtils.isNotBlank(text);
  }

  // topn lists the communityId of every returned result, so it is bounded by the page size.
  private List<Map<String, Object>> getTopN(JsonNode data) {
    List<Map<String, Object>> topN = new ArrayList<>();
    if (data == null || !data.isArray()) {
      return topN;
    }
    for (JsonNode item : data) {
      if (item.hasNonNull(Constants.COMMUNITY_ID)) {
        Map<String, Object> identifier = new HashMap<>();
        identifier.put("identifier", item.get(Constants.COMMUNITY_ID).asText());
        topN.add(identifier);
      }
    }
    return topN;
  }
}
