package com.graphhopper.converter.resources;

import com.graphhopper.converter.api.Status;
import jakarta.ws.rs.core.UriBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.Response;
import java.util.Locale;
import java.util.MissingResourceException;

/**
 * @author Robin Boldt
 */
abstract class AbstractConverterResource {

    protected final Logger LOGGER = LoggerFactory.getLogger(this.getClass());

    int fixLimit(int limit) {
        if (limit > 500) {
            return 500;
        }
        return limit;
    }

    /**
     * @return the validated point as {lat, lon} or null if point does not contain both
     */
    String[] checkInvalidParameter(boolean reverse, String query, String point) {
        String[] latLon = parsePoint(point);
        if (reverse) {
            if (latLon == null)
                throw new BadRequestException("When setting reverse=true you have to pass the point parameter in the format \"lat,lon\"");
        } else {
            if (query == null || query.trim().isEmpty()) {
                throw new BadRequestException("q cannot be empty");
            }
            if (!isValid(query, "{}[]")) {
                throw new BadRequestException("q contains invalid characters like {}[]");
            }
            if (query.length() >= 200) {
                throw new BadRequestException("q cannot be longer than 200 characters");
            }
        }
        return latLon;
    }

    static String[] parsePoint(String point) {
        if (point == null)
            return null;
        String[] cords = point.split(",", -1);
        if (cords.length > 2)
            throw new BadRequestException("You have to pass the point in the format \"lat,lon\"");
        if (cords.length < 2 || cords[0].trim().isEmpty() || cords[1].trim().isEmpty())
            return null;
        String latStr = cords[0].trim(), lonStr = cords[1].trim();
        double lat, lon;
        try {
            lat = Double.parseDouble(latStr);
            lon = Double.parseDouble(lonStr);
        } catch (RuntimeException e) {
            throw new BadRequestException("The coordinates of point need to be valid numbers");
        }
        if (Double.isNaN(lat) || Double.isNaN(lon) || lon < -180 || lon > 180 || lat < -90 || lat > 90)
            throw new BadRequestException("The coordinates of point need to be valid coordinates");
        return new String[]{latStr, lonStr};
    }

    public static boolean isValid(String input, String allowedSpecialChars) {
        for (int i = 0; i < input.length(); i++) {
            if (allowedSpecialChars.indexOf(input.charAt(i)) >= 0)
                return false;
        }
        return true;
    }

    String getLocaleFromParameter(String locale) {
        Locale lo = Locale.forLanguageTag(locale);
        if (isValid(lo)) {
            return lo.toLanguageTag();
        } else {
            return "en";
        }
    }

    boolean isValid(Locale locale) {
        try {
            return locale.getISO3Language() != null && locale.getISO3Country() != null && !locale.toLanguageTag().equals("und");
        } catch (MissingResourceException e) {
            return false;
        }
    }

    Status failIfResponseNotSuccessful(WebTarget target, Response response) {
        Status status = new Status(response.getStatus(), response.getStatusInfo().getReasonPhrase());
        if (status.code < 200 || status.code >= 300) {
            // avoid connection leaks, see #52
            response.close();
            LOGGER.error("There was an issue with the target " + redacted(target) + " the provider returned: " + status.code + " - " + status.message);
            if (status.code >= 500)
                throw new WebApplicationException("The geocoding provider responded with an unexpected error: " + status.code + " - " + status.message, 500);
            else if (status.code == 429)
                // the provider rate-limits us: answer exactly like dirigent's own rate limiter for the provider
                // (dirigent passes on status and message), not like an error in the customer's request
                throw new WebApplicationException("Please retry later", 429);
            else
                throw new BadRequestException("The geocoding provider responded with an error: " + status.code + " - " + status.message);
        }
        return status;
    }

    void logDeserializationError(WebTarget target, Status status, Exception e) {
        LOGGER.error("There was an issue with the target " + redacted(target) + " the provider returned: " + status.code + " - " + status.message, e);
    }

    /**
     * The target URI without the provider API keys, which are passed as query parameters.
     */
    static String redacted(WebTarget target) {
        return target.getUri().toString().replaceAll("([?&](?:key|apikey|api_key)=)[^&]*", "$1REDACTED");
    }
}
