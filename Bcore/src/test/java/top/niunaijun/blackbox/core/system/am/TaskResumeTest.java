package top.niunaijun.blackbox.core.system.am;

import android.app.ActivityManager;

import org.junit.Test;

import java.util.Arrays;

import top.niunaijun.blackbox.BuildConfig;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;
import static org.mockito.Mockito.*;

@SuppressWarnings("deprecation")
public class TaskResumeTest {
    @Test public void resumesOnlyTheRequestedOwnedTaskWithoutReorderPermission() {
        assumeTrue(BuildConfig.LITESPACE);
        ActivityManager manager = mock(ActivityManager.class);
        doThrow(new SecurityException("REORDER_TASKS")).when(manager).moveTaskToFront(anyInt(), anyInt());
        ActivityManager.AppTask other = task(8);
        ActivityManager.AppTask guest = task(9);
        when(manager.getAppTasks()).thenReturn(Arrays.asList(other, guest));
        assertTrue(ActivityStack.bringTaskToFront(manager, 9));
        assertFalse(ActivityStack.bringTaskToFront(manager, 10));
        verify(guest).moveToFront();
        verify(other, never()).moveToFront();
        verify(manager, never()).moveTaskToFront(anyInt(), anyInt());
    }

    private static ActivityManager.AppTask task(int id) {
        ActivityManager.AppTask task = mock(ActivityManager.AppTask.class);
        ActivityManager.RecentTaskInfo info = new ActivityManager.RecentTaskInfo();
        info.id = id;
        when(task.getTaskInfo()).thenReturn(info);
        return task;
    }
}
