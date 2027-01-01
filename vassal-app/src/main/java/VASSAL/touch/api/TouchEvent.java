/*
 *
 * Copyright (c) 2026 by The VASSAL Development Team
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Library General Public
 * License (LGPL) as published by the Free Software Foundation.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Library General Public License for more details.
 *
 * You should have received a copy of the GNU Library General Public
 * License along with this library; if not, copies are available
 * at http://www.opensource.org.
 */
package VASSAL.touch.api;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A change to the set of fingers that touch one window, as delivered by a {@link TouchSource} to that window's sink.
 * The event does not name the window, and touches of other windows are not in it. A source may use the same touch id in two
 * windows at the same time.
 *
 * @param type what changed
 * @param changedId id of the finger that changed; {@code -1} for {@link Type#CANCEL}
 * @param points every active finger of the window after the change; for {@link Type#UP} it still contains the lifted
 *               finger with its last position
 * @param timeNanos event time on the {@code System.nanoTime()} base
 */
public record TouchEvent(Type type, int changedId, List<TouchPoint> points, long timeNanos) {

  /** The kind of change. */
  public enum Type {
    /** A finger touched the surface. */
    DOWN,
    /** A finger moved. */
    MOVE,
    /** A finger was lifted. */
    UP,
    /** Every active touch of the window is cancelled, for example because it lost the touch or the OS took it over. */
    CANCEL
  }

  /**
   * Validates the event and copies {@code points}.
   *
   * @throws NullPointerException if {@code type}, {@code points} or an element of {@code points} is null
   * @throws IllegalArgumentException if two points share an id, if a CANCEL event has a {@code changedId}
   *                                  other than {@code -1}, or if another event's {@code changedId} is not in
   *                                  {@code points}
   */
  public TouchEvent {
    Objects.requireNonNull(type, "type");
    points = List.copyOf(points);
    final Set<Integer> ids = new HashSet<>();
    for (final TouchPoint p : points) {
      if (!ids.add(p.id())) {
        throw new IllegalArgumentException("duplicate touch id " + p.id());
      }
    }
    if (type == Type.CANCEL) {
      if (changedId != -1) {
        throw new IllegalArgumentException("CANCEL needs changedId -1, got " + changedId);
      }
    }
    else if (!ids.contains(changedId)) {
      throw new IllegalArgumentException("changedId " + changedId + " is not in points");
    }
  }
}
