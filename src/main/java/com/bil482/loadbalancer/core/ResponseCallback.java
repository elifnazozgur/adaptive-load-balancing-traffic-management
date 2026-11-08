package com.bil482.loadbalancer.core;

/** Receives one final response per handle call (SAO Figure 8.5, SRS UC-01 step 7). */
@FunctionalInterface
public interface ResponseCallback {

    /** Invoked once when the request completes or is rejected. */
    void onComplete(Response response);
}
