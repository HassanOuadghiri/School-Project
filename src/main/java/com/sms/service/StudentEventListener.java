package com.sms.service;

/**
 * <b>Observer pattern</b>: implemented by anything that must react to data changes (the GUI table,
 * the chart, the caching decorator). Listeners are called on the thread that made the change,
 * after the transaction committed; GUI listeners must hop to the Event Dispatch Thread themselves.
 */
@FunctionalInterface
public interface StudentEventListener {

    /**
     * Called after a change was committed.
     *
     * @param event description of the change
     */
    void onStudentEvent(StudentEvent event);
}
