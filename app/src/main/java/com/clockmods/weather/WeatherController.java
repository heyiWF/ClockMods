package com.clockmods.weather;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import com.clockmods.LocaleManager;
import com.clockmods.R;
import com.clockmods.background.ClockPreferences;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static com.clockmods.weather.WeatherModels.Status;
import static com.clockmods.weather.WeatherModels.WeatherDisplayData;
import static com.clockmods.weather.WeatherModels.WeatherState;

public final class WeatherController {
    public interface Listener { void onWeatherState(WeatherState state); }

    private static final long LOCATION_TIMEOUT_MS = 15000L;
    private final Context context;
    private final Listener listener;
    private final LocationManager locationManager;
    private final WeatherRepository repository;
    private final ClockPreferences preferences;
    private final Boolean detailedOverride;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private boolean running;
    private int generation;
    private int intervalMinutes = 30;
    // Whether the listener already holds weather data. Background refreshes then stay
    // silent, so the visible line swaps old data for new without a loading state.
    private boolean hasData;
    private LocationListener locationListener;
    private Runnable locationTimeout;

    public WeatherController(Context context, Listener listener) {
        this(context, listener, null);
    }

    public WeatherController(Context context, Listener listener, Boolean detailedOverride) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        this.detailedOverride = detailedOverride;
        locationManager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        repository = new WeatherRepository(context);
        preferences = new ClockPreferences(context);
    }

    public void start(int intervalMinutes) {
        handler.removeCallbacksAndMessages(null);
        removeLocationListener();
        generation++;
        running = true;
        this.intervalMinutes = intervalMinutes;
        WeatherDisplayData cached = getCached();
        if (cached != null) {
            hasData = true;
            listener.onWeatherState(new WeatherState(Status.SUCCESS, cached, null));
        }
        boolean incompatible = cached != null && !cached.satisfies(isDetailedRequired());
        refreshIfNeeded(cached, incompatible);
    }

    public void refreshNow() { refreshIfNeeded(getCached(), true); }

    public void stop() {
        running = false;
        generation++;
        handler.removeCallbacksAndMessages(null);
        removeLocationListener();
    }

    public void shutdown() { stop(); executor.shutdownNow(); }

    private void refreshIfNeeded(WeatherDisplayData cached, boolean force) {
        if (!running) return;
        long maxAge = intervalMinutes * 60L * 1000L;
        if (!force && cached != null && System.currentTimeMillis() < WeatherDay.nextMidnight(cached.updatedAt, preferences.getTimeZoneId())
                && System.currentTimeMillis() - cached.updatedAt < maxAge) {
            schedule(maxAge - (System.currentTimeMillis() - cached.updatedAt));
            return;
        }
        if (isManualLocation()) {
            if (!hasData) listener.onWeatherState(WeatherState.of(Status.LOADING, msg(R.string.weather_fetching)));
            fetchManual(++generation);
            return;
        }
        if (!hasLocationPermission()) {
            // Permission is a prerequisite owned by the visible screen, not a fetch failure.
            if (!hasData) listener.onWeatherState(WeatherState.of(Status.IDLE, msg(R.string.weather_waiting_permission)));
            return;
        }
        if (!hasData) listener.onWeatherState(WeatherState.of(Status.LOADING, msg(R.string.weather_fetching)));
        requestLocation();
    }

    @SuppressWarnings("MissingPermission")
    private void requestLocation() {
        removeLocationListener();
        final int requestGeneration = ++generation;
        Location best = newest(lastKnownLocation(LocationManager.NETWORK_PROVIDER),
                lastKnownLocation(LocationManager.GPS_PROVIDER));
        if (best != null && System.currentTimeMillis() - best.getTime() >= 0
                && System.currentTimeMillis() - best.getTime() < 10L * 60L * 1000L) {
            fetch(best, requestGeneration);
            return;
        }
        locationListener = new LocationListener() {
            @Override public void onLocationChanged(Location location) {
                if (!running || requestGeneration != generation || locationListener != this) return;
                removeLocationListener();
                fetch(location, requestGeneration);
            }
            @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
            @Override public void onProviderEnabled(String provider) { }
            @Override public void onProviderDisabled(String provider) { }
        };
        boolean requested = requestProvider(LocationManager.NETWORK_PROVIDER);
        requested |= requestProvider(LocationManager.GPS_PROVIDER);
        if (!requested) {
            removeLocationListener();
            reportFailure(Status.LOCATION_UNAVAILABLE, msg(R.string.weather_location_unavailable));
            schedule(intervalMinutes * 60L * 1000L);
            return;
        }
        final Location fallback = best;
        locationTimeout = new Runnable() {
            @Override public void run() {
                if (!running || requestGeneration != generation || locationListener == null) return;
                removeLocationListener();
                if (fallback != null) fetch(fallback, requestGeneration);
                else {
                    reportFailure(Status.LOCATION_UNAVAILABLE, msg(R.string.weather_location_unavailable));
                    schedule(intervalMinutes * 60L * 1000L);
                }
            }
        };
        handler.postDelayed(locationTimeout, LOCATION_TIMEOUT_MS);
    }

    private Location lastKnownLocation(String provider) {
        if (locationManager == null) return null;
        try {
            return locationManager.getLastKnownLocation(provider);
        } catch (SecurityException | IllegalArgumentException unavailable) {
            return null;
        }
    }

    private boolean requestProvider(String provider) {
        if (locationManager == null) return false;
        try {
            if (!locationManager.isProviderEnabled(provider)) return false;
            locationManager.requestLocationUpdates(provider, 0L, 0f, locationListener);
            return true;
        } catch (SecurityException | IllegalArgumentException unavailable) {
            return false;
        }
    }

    private void fetch(final Location location, final int requestGeneration) {
        if (!QWeatherConfig.isConfigured()) {
            reportFailure(Status.CONFIG_ERROR, msg(R.string.weather_not_configured));
            return;
        }
        executor.execute(new Runnable() {
            @Override public void run() {
                try {
                    final WeatherDisplayData data = new QWeatherClient(context, QWeatherConfig.apiHost())
                            .fetch(location.getLatitude(), location.getLongitude(),
                                    isDetailedRequired());

                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (!running || requestGeneration != generation) return;
                            repository.save(data, ClockPreferences.WEATHER_LOCATION_AUTOMATIC);
                            hasData = true;
                            listener.onWeatherState(new WeatherState(Status.SUCCESS, data, null));
                            schedule(intervalMinutes * 60L * 1000L);
                        }
                    });
                } catch (final Exception error) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (!running || requestGeneration != generation) return;
                            reportFailure(Status.NETWORK_ERROR,
                                    msg(R.string.weather_fetch_failed, describeError(error)));
                            schedule(intervalMinutes * 60L * 1000L);
                        }
                    });
                }
            }
        });
    }

    private void fetchManual(final int requestGeneration) {
        if (!QWeatherConfig.isConfigured()) {
            reportFailure(Status.CONFIG_ERROR, msg(R.string.weather_not_configured));
            return;
        }
        final String locationId = preferences.getWeatherLocationId();
        final String city = preferences.getWeatherCity();
        final String district = preferences.getWeatherDistrict();
        final boolean detailed = isDetailedRequired();
        final boolean english = preferences.isClockUseEnglish();
        final double latitude = preferences.getWeatherLatitude();
        final double longitude = preferences.getWeatherLongitude();
        executor.execute(new Runnable() {
            @Override public void run() {
                try {
                    double lat = latitude;
                    double lon = longitude;
                    String displayCity = city;
                    String displayDistrict = district;
                    boolean needCoordinates = detailed && (Double.isNaN(lat) || Double.isNaN(lon));
                    // Load the catalog when coordinates are missing, or to localize the stored
                    // (Chinese) city/district names to English for display.
                    if (english || needCoordinates) {
                        WeatherLocationCatalog.LocationEntry entry =
                                WeatherLocationCatalog.load(context).findById(locationId);
                        if (entry != null) {
                            if (needCoordinates) { lat = entry.latitude; lon = entry.longitude; }
                            if (english) {
                                displayCity = entry.displayCity(true);
                                displayDistrict = entry.displayDistrict(true);
                            }
                        }
                    }
                    final WeatherDisplayData data = new QWeatherClient(context, QWeatherConfig.apiHost())
                            .fetchLocation(locationId, displayCity, displayDistrict, lat, lon, detailed);

                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (!running || requestGeneration != generation) return;
                            repository.save(data, ClockPreferences.WEATHER_LOCATION_MANUAL);
                            hasData = true;
                            listener.onWeatherState(new WeatherState(Status.SUCCESS, data, null));
                            schedule(intervalMinutes * 60L * 1000L);
                        }
                    });
                } catch (final Exception error) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (!running || requestGeneration != generation) return;
                            reportFailure(Status.NETWORK_ERROR,
                                    msg(R.string.weather_fetch_failed, describeError(error)));
                            schedule(intervalMinutes * 60L * 1000L);
                        }
                    });
                }
            }
        });
    }

    private boolean isManualLocation() {
        return ClockPreferences.WEATHER_LOCATION_MANUAL.equals(preferences.getWeatherLocationMode());
    }

    private boolean isDetailedRequired() {
        return detailedOverride != null ? detailedOverride : preferences.isWeatherDetailed();
    }

    private WeatherDisplayData getCached() {
        String source = isManualLocation() ? ClockPreferences.WEATHER_LOCATION_MANUAL
                : ClockPreferences.WEATHER_LOCATION_AUTOMATIC;
        return repository.getCached(source, preferences.getWeatherLocationId());
    }

    private void schedule(long delay) {
        long now = System.currentTimeMillis();
        delay = Math.min(delay, WeatherDay.nextMidnight(now, preferences.getTimeZoneId()) - now);
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(new Runnable() { @Override public void run() { refreshNow(); } }, Math.max(1L, delay));
    }

    private boolean hasLocationPermission() {
        return android.os.Build.VERSION.SDK_INT < 23
                || context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void removeLocationListener() {
        if (locationTimeout != null) {
            handler.removeCallbacks(locationTimeout);
            locationTimeout = null;
        }
        if (locationListener != null) {
            try { if (locationManager != null) locationManager.removeUpdates(locationListener); } catch (SecurityException ignored) { }
            locationListener = null;
        }
    }

    private static Location newest(Location first, Location second) {
        if (first == null) return second;
        if (second == null) return first;
        return first.getTime() >= second.getTime() ? first : second;
    }

    private static String describeError(Throwable error) {
        String message = error.getMessage();
        if (message != null && message.trim().length() > 0) return message.trim();
        return error.getClass().getSimpleName();
    }

    private void reportFailure(Status status, String detail) {
        // A failed background refresh keeps the data already on screen; only a load
        // without data surfaces the failure.
        if (hasData) return;
        WeatherFailureFeedback.showOnce(context, detail);
        listener.onWeatherState(WeatherState.of(status,
                WeatherFailureFeedback.placeholder(context)));
    }

    private String msg(int resId) {
        return LocaleManager.wrap(context).getString(resId);
    }

    private String msg(int resId, Object... args) {
        return LocaleManager.wrap(context).getString(resId, args);
    }
}
