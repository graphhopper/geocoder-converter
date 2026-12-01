package com.graphhopper.converter.resources;

import com.codahale.metrics.annotation.Timed;
import com.graphhopper.converter.api.OpenCageDataResponse;
import com.graphhopper.converter.api.Status;
import com.graphhopper.converter.core.Converter;
import org.glassfish.jersey.client.ClientProperties;

import jakarta.ws.rs.*;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.Response;

/**
 * This class requests the geocoding service from opencagedata.com
 *
 * @author Peter Karich
 */
@Path("/opencagedata")
@Produces("application/json; charset=utf-8")
public class ConverterResourceOpenCageData extends AbstractConverterResource {

    private final String url;
    private final String key;
    private final Client jerseyClient;

    public ConverterResourceOpenCageData(String url, String key, Client jerseyClient) {
        this.url = url;
        this.key = key;
        this.jerseyClient = jerseyClient;
    }

    @GET
    @Timed
    public Response handle(@QueryParam("q") @DefaultValue("") String query,
                           @QueryParam("limit") @DefaultValue("5") int limit,
                           @QueryParam("locale") @DefaultValue("") String locale,
                           @QueryParam("countrycode") @DefaultValue("") String countrycode,
                           @QueryParam("bounds") @DefaultValue("") String bounds,
                           @QueryParam("nominatim") @DefaultValue("false") boolean nominatim,
                           @QueryParam("no_record") @DefaultValue("false") boolean no_record,
                           @QueryParam("find_osm_id") @DefaultValue("true") boolean find_osm_id,
                           @QueryParam("reverse") @DefaultValue("false") boolean reverse,
                           @QueryParam("point") @DefaultValue("") String point
    ) {
        limit = fixLimit(limit);
        String[] latLon = checkInvalidParameter(reverse, query, point);

        WebTarget target = jerseyClient.target(url).queryParam("limit", limit);
        if (reverse) {
            target = target.queryParam("q", latLon[0] + "," + latLon[1]);
        } else {
            // forward geocoding request can have and additional location preference via "proximity"
            target = target.queryParam("q", query);
            if (latLon != null)
                target = target.queryParam("proximity", latLon[0] + "," + latLon[1]);
        }

        target = target.queryParam("key", key);

        if (!find_osm_id) {
            target = target.queryParam("no_annotations", "1");
        }

        if (nominatim) {
            target = target.queryParam("only_nominatim", "1");
        }

        if (no_record) {
            target = target.queryParam("no_record", "1");
        }

        if (!locale.isEmpty()) {
            locale = getLocaleFromParameter(locale);
            target = target.queryParam("language", locale);
        }

        if (!countrycode.isEmpty()) {
            target = target.queryParam("countrycode", countrycode);
        }

        if (!bounds.isEmpty()) {
            target = target.queryParam("bounds", bounds);
        }

        // OpenCage answers within 5s except during its incidents, when some requests hang: give up after 5s and
        // let ProviderRetry try once more, which still fits dirigent's 12s
        Response response = target.request().property(ClientProperties.READ_TIMEOUT, 5000).accept("application/json").get();
        Status status = failIfResponseNotSuccessful(target, response);

        try {
            OpenCageDataResponse ocdResponse = response.readEntity(OpenCageDataResponse.class);
            return Converter.convertFromOpenCageData(ocdResponse, ocdResponse.status, locale);
        } catch (Exception e) {
            logDeserializationError(target, status, e);
            throw new BadRequestException("error deserializing geocoding feed");
        } finally {
            response.close();
        }
    }
}
