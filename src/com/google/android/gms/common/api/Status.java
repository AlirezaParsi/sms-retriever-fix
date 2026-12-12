package com.google.android.gms.common.api;

import android.os.Parcel;
import android.os.Parcelable;

public final class Status implements Parcelable {
    final int code;

    public Status(int code) { this.code = code; }

    @Override public int describeContents() { return 0; }

    @Override public void writeToParcel(Parcel p, int flags) {
        p.writeInt(0xFFFF0000 | 0x4F45);
        p.writeInt(0);
        int start = p.dataPosition();
        p.writeInt((4 << 16) | 1);
        p.writeInt(code);

        int end = p.dataPosition();
        p.setDataPosition(start - 4);
        p.writeInt(end - start);
        p.setDataPosition(end);
    }

    public static final Creator<Status> CREATOR = new Creator<Status>() {
        public Status createFromParcel(Parcel p) { return new Status(0); }
        public Status[] newArray(int n) { return new Status[n]; }
    };
}
