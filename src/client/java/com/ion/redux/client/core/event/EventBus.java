package com.ion.redux.client.core.event;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

public final class EventBus {

    private final Map<Class<? extends Event>, EventData[]> listenerCache = new HashMap<>();
    private final Map<Object, List<EventData>> registeredObjects = new HashMap<>();

    public void register(Object object) {
        if (registeredObjects.containsKey(object)) return;

        List<EventData> objectData = new ArrayList<>();
        MethodHandles.Lookup lookup = MethodHandles.lookup();

        for (Method method : object.getClass().getDeclaredMethods()) {
            if (Modifier.isStatic(method.getModifiers())) continue;
            if (!method.isAnnotationPresent(EventTarget.class)) continue;
            if (method.getParameterCount() != 1) continue;

            Class<?> paramType = method.getParameterTypes()[0];
            if (!Event.class.isAssignableFrom(paramType)) continue;

            @SuppressWarnings("unchecked")
            Class<? extends Event> eventClass = (Class<? extends Event>) paramType;
            EventTarget annotation = method.getAnnotation(EventTarget.class);

            try {
                method.setAccessible(true);
                MethodHandle handle = lookup.unreflect(method);
                EventData data = new EventData(object, handle, annotation.priority(), eventClass);
                objectData.add(data);
            } catch (IllegalAccessException e) {
                e.printStackTrace();
            }
        }

        if (!objectData.isEmpty()) {
            registeredObjects.put(object, objectData);
            rebuildCache();
        }
    }

    public void unregister(Object object) {
        List<EventData> removed = registeredObjects.remove(object);
        if (removed != null) {
            rebuildCache();
        }
    }

    public <T extends Event> T post(T event) {
        EventData[] listeners = listenerCache.get(event.getClass());
        if (listeners == null) return event;

        for (int i = 0; i < listeners.length; i++) {
            try {
                listeners[i].handle.invoke(listeners[i].target, event);
            } catch (Throwable t) {
                t.printStackTrace();
            }
        }

        return event;
    }

    private void rebuildCache() {
        Map<Class<? extends Event>, List<EventData>> map = new HashMap<>();

        for (List<EventData> list : registeredObjects.values()) {
            for (EventData data : list) {
                map.computeIfAbsent(data.eventClass, k -> new ArrayList<>()).add(data);
            }
        }

        listenerCache.clear();

        for (Map.Entry<Class<? extends Event>, List<EventData>> entry : map.entrySet()) {
            List<EventData> list = entry.getValue();
            list.sort(Comparator.comparingInt(a -> a.priority));
            listenerCache.put(entry.getKey(), list.toArray(new EventData[0]));
        }
    }

    private static final class EventData {
        private final Object target;
        private final MethodHandle handle;
        private final byte priority;
        private final Class<? extends Event> eventClass;

        private EventData(Object target, MethodHandle handle, byte priority, Class<? extends Event> eventClass) {
            this.target = target;
            this.handle = handle;
            this.priority = priority;
            this.eventClass = eventClass;
        }
    }
}