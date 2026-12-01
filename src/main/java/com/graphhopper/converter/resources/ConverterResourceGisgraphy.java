package com.graphhopper.converter.resources;

import com.codahale.metrics.annotation.Timed;
import com.graphhopper.converter.api.GisgraphyGeocodingResult;
import com.graphhopper.converter.api.GisgraphySearchResult;
import com.graphhopper.converter.api.Status;
import com.graphhopper.converter.core.Converter;

import jakarta.ws.rs.*;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.Response;

/**
 * @author David Masclet
 */
@Path("/gisgraphy")
@Produces("application/json; charset=utf-8")
public class ConverterResourceGisgraphy extends AbstractConverterResource {

    // all webservices
    private static final String ADDRESS_PARAMETER = "address";
    private static final String LAT_PARAMETER = "lat";
    private static final String LONG_PARAMETER = "lng";
    private static final String COUNTRY_PARAMETER = "country";
    private static final String RADIUS_PARAMETER = "radius";
    private static final String DEFAULT_FORMAT = "json";
    private static final String FORMAT_PARAMETER = "format";
    private static final String APIKEY_PARAMETER = "apikey";
    // geocoding specid=fic
    private static final String GEOCODING_LIMIT_PARAMETER = "limitnbresult";
    // search
    private static final String SEARCH_LIMIT_PARAMETER = "to";
    private static final String SEARCH_QUERY_PARAMETER = "q";

    private final String geocodingUrl;
    private final String reverseGeocodingUrl;
    private final String searchURL;
    private final String apiKey;
    private final Client jerseyClient;

    public ConverterResourceGisgraphy(String geocodingUrl,
                                      String reverseGeocodingUrl, String searchURL, String apiKey,
                                      Client jerseyClient) {
        this.geocodingUrl = geocodingUrl;
        this.reverseGeocodingUrl = reverseGeocodingUrl;
        this.searchURL = searchURL;
        this.jerseyClient = jerseyClient;
        this.apiKey = apiKey;
    }

    @GET
    @Timed
    public Response handle(@QueryParam("q") @DefaultValue("") String query,
                           @QueryParam("point") @DefaultValue("") String point,
                           @QueryParam("radius") @DefaultValue("") String radius,
                           @QueryParam("country") @DefaultValue("") String country,
                           @QueryParam("limit") @DefaultValue("5") Integer limit,
                           @QueryParam("reverse") @DefaultValue("false") boolean reverse,
                           @QueryParam("autocomplete") @DefaultValue("false") boolean autocomplete) {
        limit = fixLimit(limit);
        String[] latLon = checkParameters(query, reverse, autocomplete, point);

        WebTarget target;
        if (reverse) {
            target = buildReverseGeocodingTarget(query, latLon, radius,
                    country, limit);
        } else if (autocomplete) {
            target = buildAutocompleteTarget(query, latLon, radius, country,
                    limit);
        } else {
            target = buildGeocodingTarget(query, latLon, radius, country,
                    limit);
        }

        Response response = target.request().accept("application/json").get();
        Status status = failIfResponseNotSuccessful(target, response);

        try {
            if (!autocomplete) {
                GisgraphyGeocodingResult feed = response
                        .readEntity(GisgraphyGeocodingResult.class);
                return Converter.convertFromGisgraphyList(feed.result, status);
            } else {
                GisgraphySearchResult feed = response
                        .readEntity(GisgraphySearchResult.class);
                return Converter.convertFromGisgraphySearchList(feed.getResponse(), status);
            }
        } catch (Exception e) {
            logDeserializationError(target, status, e);
            throw new BadRequestException("error deserializing geocoding feed");
        } finally {
            response.close();
        }
    }

    private String[] checkParameters(String query, boolean reverse, boolean autocomplete, String point) {
        if (reverse && autocomplete) {
            throw new BadRequestException("autocomplete is not available in reverse geocoding request, set reverse or autocomplete to false but not both");
        }
        return super.checkInvalidParameter(reverse, query, point);
    }

    private WebTarget buildGeocodingTarget(String query, String[] latLon,
                                           String radius, String country, int limit) {
        WebTarget target = buildBaseTarget(latLon, geocodingUrl)
                .queryParam(ADDRESS_PARAMETER, query);
        target = addRadiusAndCountryToTarget(radius, country, target);
        if (limit > 0) {
            target = target.queryParam(GEOCODING_LIMIT_PARAMETER, limit);
        }
        return target;
    }

    private WebTarget buildAutocompleteTarget(String query, String[] latLon,
                                              String radius, String country, int limit) {
        WebTarget target = buildBaseTarget(latLon, searchURL)
                .queryParam(SEARCH_QUERY_PARAMETER, query)
                .queryParam("suggest", "true");
        target = addRadiusAndCountryToTarget(radius, country, target);
        if (limit > 0) {
            target = target.queryParam(SEARCH_LIMIT_PARAMETER, limit);
        }
        return target;
    }

    private WebTarget buildReverseGeocodingTarget(String query, String[] latLon,
                                                  String radius, String country, int limit) {
        return buildBaseTarget(latLon, reverseGeocodingUrl);
    }

    protected WebTarget buildBaseTarget(String[] latLon, String URL) {
        WebTarget target = jerseyClient.target(URL)
                .queryParam(FORMAT_PARAMETER, DEFAULT_FORMAT);

        if (apiKey != null && !apiKey.isEmpty()) {
            target = target.queryParam(APIKEY_PARAMETER, apiKey);
        }
        if (latLon != null) {
            target = target.queryParam(LAT_PARAMETER, latLon[0]).queryParam(LONG_PARAMETER, latLon[1]);
        }
        return target;
    }

    protected WebTarget addRadiusAndCountryToTarget(String radius,
                                                    String country, WebTarget target) {
        if (!radius.isEmpty()) {
            target = target.queryParam(RADIUS_PARAMETER, radius);
        }
        if (!country.isEmpty()) {
            target = target.queryParam(COUNTRY_PARAMETER, country);
        }
        return target;
    }

}
