package com.igot.cb.community.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.igot.cb.pores.elasticsearch.dto.SearchCriteria;
import com.igot.cb.pores.util.ApiResponse;
import java.util.Map;
import org.springframework.web.multipart.MultipartFile;

/**
 * @author mahesh.vakkund
 */
public interface CommunityManagementService {

    ApiResponse create(JsonNode demandsJson, String authToken);

    ApiResponse read(String communityId, String authToken);

    ApiResponse delete(String communityId, String authToken);

    ApiResponse update(JsonNode communityDetails, String authToken);

    ApiResponse joinCommunity(Map<String, Object> request, String authToken);

    ApiResponse communitiesJoinedByUser(String authToken);

    ApiResponse listOfUsersJoined(String authToken, Map<String, Object> requestPayload);

    ApiResponse unJoinCommunity(Map<String, Object> request, String authToken);

    ApiResponse searchCommunity(SearchCriteria searchCriteria);

    /** Community search for the API: runs the search, then pushes the SEARCH telemetry event. */
    ApiResponse searchCommunity(SearchCriteria searchCriteria, String authToken, String channel);

    ApiResponse categoryCreate(JsonNode communityDetails, String authToken);

    ApiResponse readCategory(String categoryId, String authToken);

    ApiResponse deleteCategory(String categoryId, String authToken);

    ApiResponse updateCategory(JsonNode categoryDetails, String authToken);

    ApiResponse listOfCategory();

    ApiResponse listOfSubCategory(SearchCriteria searchCriteria);

    ApiResponse lisAllCategoryWithSubCat();

    ApiResponse getPopularCommunitiesByField(Map<String, Object> payload);

    ApiResponse report(String token, Map<String, Object> reportData);

    ApiResponse uploadFile(MultipartFile multipartFile, String communityId);

    ApiResponse searchTopic(SearchCriteria searchCriteria);

    ApiResponse listAllCommunitiesJoinedByUser(String authToken);

    ApiResponse publish(JsonNode communityDetails, String authToken);

    ApiResponse searchCommunityFromPrimary(SearchCriteria searchCriteria);

    ApiResponse read(String communityId);

    ApiResponse syncUserWithCommunity(MultipartFile file);

    ApiResponse adminJoinCommunity(Map<String, Object> request, String authToken);

    ApiResponse adminUnjoinCommunity(Map<String, Object> request, String authToken);
}
