package com.igot.cb.community.service;

import com.igot.cb.pores.elasticsearch.dto.SearchCriteria;
import com.igot.cb.pores.util.ApiResponse;

public interface TelemetryService {

  void pushSearchEvent(SearchCriteria searchCriteria, ApiResponse response, String authToken,
      String channel);

}
