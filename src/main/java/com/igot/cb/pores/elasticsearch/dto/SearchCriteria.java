package com.igot.cb.pores.elasticsearch.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class SearchCriteria {

    private HashMap<String, Object> filterCriteriaMap;

    private List<String> requestedFields;

    private int pageNumber;

    private int pageSize;

    private String orderBy;

    private String orderDirection;

    private String searchString;

    private List<String> facets;

    private Map<String, Object> query;

    private boolean overrideCache;

    // Telemetry correlation data ({id, type} or a list of them). Write-only, so it is read from the
    // request but never serialized into the search cache key.
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private Object cdata;
}
