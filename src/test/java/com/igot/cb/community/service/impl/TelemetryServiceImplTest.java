package com.igot.cb.community.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.igot.cb.authentication.util.AccessTokenValidator;
import com.igot.cb.community.kafka.producer.Producer;
import com.igot.cb.pores.elasticsearch.dto.SearchCriteria;
import com.igot.cb.pores.elasticsearch.dto.SearchResult;
import com.igot.cb.pores.util.ApiResponse;
import com.igot.cb.pores.util.CbServerProperties;
import com.igot.cb.pores.util.Constants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TelemetryServiceImplTest {

    @Mock
    private Producer producer;

    @Mock
    private CbServerProperties cbServerProperties;

    @Mock
    private AccessTokenValidator accessTokenValidator;

    private TelemetryServiceImpl telemetryService;

    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        telemetryService = new TelemetryServiceImpl(producer, cbServerProperties, accessTokenValidator);
        lenient().when(cbServerProperties.getTelemetryRawTopic()).thenReturn("dev.telemetry.raw");
        lenient().when(cbServerProperties.getTelemetryEnv()).thenReturn("community");
        lenient().when(cbServerProperties.getTelemetryDefaultChannel()).thenReturn("default-channel");
        lenient().when(cbServerProperties.getTelemetryPdataId()).thenReturn("dev.community.service");
        lenient().when(cbServerProperties.getTelemetryPdataPid()).thenReturn("community-service");
        lenient().when(cbServerProperties.getTelemetryPdataVer()).thenReturn("1.0");
    }

    private Map<String, Object> cdataEntry(Object id, Object type) {
        Map<String, Object> entry = new HashMap<>();
        entry.put("id", id);
        entry.put("type", type);
        return entry;
    }

    private SearchCriteria criteria() {
        SearchCriteria criteria = new SearchCriteria();
        criteria.setSearchString("ai");
        HashMap<String, Object> filters = new HashMap<>();
        filters.put("status", "active");
        criteria.setFilterCriteriaMap(filters);
        criteria.setOrderBy("createdOn");
        criteria.setOrderDirection("desc");
        criteria.setCdata(cdataEntry("session-1", "global-search"));
        return criteria;
    }

    private ApiResponse successResponse() {
        SearchResult searchResult = new SearchResult();
        searchResult.setTotalCount(7);
        searchResult.setData(mapper.valueToTree(Arrays.asList(
            Map.of(Constants.COMMUNITY_ID, "c1"), Map.of("name", "no id"), Map.of(Constants.COMMUNITY_ID, "c2"))));
        ApiResponse response = new ApiResponse();
        response.setResponseCode(HttpStatus.OK);
        response.getResult().put(Constants.SEARCH_RESULTS, searchResult);
        return response;
    }

    @Test
    @SuppressWarnings("unchecked")
    void pushSearchEventSendsSearchEventWithCdataInContext() {
        when(accessTokenValidator.verifyUserToken("token")).thenReturn("user-1");

        telemetryService.pushSearchEvent(criteria(), successResponse(), "token", "org-1");

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(producer).push(eq("dev.telemetry.raw"), eventCaptor.capture());
        Map<String, Object> event = (Map<String, Object>) eventCaptor.getValue();
        assertEquals("SEARCH", event.get("eid"));
        assertEquals("3.0", event.get("ver"));
        assertEquals(Map.of("id", "user-1", "type", "User"), event.get("actor"));

        Map<String, Object> context = (Map<String, Object>) event.get("context");
        assertEquals("org-1", context.get("channel"));
        assertEquals("community", context.get("env"));
        assertEquals(Map.of("id", "dev.community.service", "pid", "community-service", "ver", "1.0"), context.get("pdata"));
        assertEquals(List.of(cdataEntry("session-1", "global-search")), context.get("cdata"));
        assertFalse(event.containsKey("cdata"));

        Map<String, Object> edata = (Map<String, Object>) event.get("edata");
        assertEquals("community", edata.get("type"));
        assertEquals("ai", edata.get("query"));
        assertEquals(Map.of(), edata.get("filters"));
        assertEquals(Map.of("createdOn", "desc"), edata.get("sort"));
        assertEquals(7L, edata.get("size"));
        assertEquals(List.of(Map.of("identifier", "c1"), Map.of("identifier", "c2")), edata.get("topn"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void pushSearchEventUsesSystemActorAndDefaultChannelWithoutUser() {
        SearchCriteria criteria = criteria();
        criteria.setCdata(null);

        telemetryService.pushSearchEvent(criteria, successResponse(), null, null);

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(producer).push(eq("dev.telemetry.raw"), eventCaptor.capture());
        verify(accessTokenValidator, never()).verifyUserToken(anyString());
        Map<String, Object> event = (Map<String, Object>) eventCaptor.getValue();
        assertEquals(Map.of("id", "dev.community.service", "type", "System"), event.get("actor"));
        Map<String, Object> context = (Map<String, Object>) event.get("context");
        assertEquals("default-channel", context.get("channel"));
        assertFalse(context.containsKey("cdata"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void pushSearchEventListsEveryReturnedCommunityInTopn() {
        ApiResponse response = successResponse();
        SearchResult searchResult = (SearchResult) response.getResult().get(Constants.SEARCH_RESULTS);
        searchResult.setData(mapper.valueToTree(java.util.stream.IntStream.range(0, 7)
            .mapToObj(i -> Map.of(Constants.COMMUNITY_ID, "c" + i)).toList()));

        telemetryService.pushSearchEvent(criteria(), response, null, "org-1");

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(producer).push(eq("dev.telemetry.raw"), eventCaptor.capture());
        Map<String, Object> edata = (Map<String, Object>) ((Map<String, Object>) eventCaptor.getValue()).get("edata");
        assertEquals(7, ((List<?>) edata.get("topn")).size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void pushSearchEventSendsEmptyTopnWhenNoResultData() {
        ApiResponse response = successResponse();
        ((SearchResult) response.getResult().get(Constants.SEARCH_RESULTS)).setData(null);

        telemetryService.pushSearchEvent(criteria(), response, null, "org-1");

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(producer).push(eq("dev.telemetry.raw"), eventCaptor.capture());
        Map<String, Object> edata = (Map<String, Object>) ((Map<String, Object>) eventCaptor.getValue()).get("edata");
        assertEquals(List.of(), edata.get("topn"));
    }

    @Test
    void pushSearchEventSkipsFailedSearchAndMissingTopic() {
        ApiResponse failed = new ApiResponse();
        failed.setResponseCode(HttpStatus.BAD_REQUEST);
        telemetryService.pushSearchEvent(criteria(), failed, "token", "org-1");

        when(cbServerProperties.getTelemetryRawTopic()).thenReturn("");
        telemetryService.pushSearchEvent(criteria(), successResponse(), "token", "org-1");

        verify(producer, never()).push(anyString(), any());
    }

    @Test
    void pushSearchEventNeverThrows() {
        when(accessTokenValidator.verifyUserToken("token")).thenReturn("user-1");
        doThrow(new RuntimeException("kafka down")).when(producer).push(anyString(), any());

        telemetryService.pushSearchEvent(criteria(), successResponse(), "token", "org-1");

        verify(producer).push(anyString(), any());
    }

    @Test
    void getCdataAcceptsObjectOrListAndDropsInvalidEntries() {
        Map<String, Object> valid = cdataEntry("session-1", "global-search");
        assertEquals(List.of(valid), TelemetryServiceImpl.getCdata(valid));
        assertEquals(List.of(valid), TelemetryServiceImpl.getCdata(Arrays.asList(
            valid, cdataEntry("", "global-search"), cdataEntry("session-2", null), "invalid")));
        assertTrue(TelemetryServiceImpl.getCdata(null).isEmpty());
        assertTrue(TelemetryServiceImpl.getCdata("invalid").isEmpty());
    }
}
