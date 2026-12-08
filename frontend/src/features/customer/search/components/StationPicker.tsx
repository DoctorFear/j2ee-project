// Hộp chọn bến xe phân nhóm theo tỉnh và tìm kiếm nhanh
import { useRef, useState, type ReactNode } from "react";
import { Building2, Check, ChevronDown, LocateFixed, MapPin } from "lucide-react";
import { Popover } from "radix-ui";
import { Input } from "@/components/ui/input";
import type { Station } from "@/features/customer/types/station";
import { normalize } from "@/lib/text";

// Mở danh sách bến xe và giữ lựa chọn theo mã trạm
export default function StationPicker({
  label,
  value,
  onChange,
  children,
  stations,
}: {
  label: string;
  value: string;
  onChange: (id: string) => void;
  children?: ReactNode;
  stations: Station[];
}) {
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState("");
  const searchRef = useRef<HTMLInputElement>(null);
  const selected = stations.find((s) => s.id === value);
  const visible = stations.filter((s) => normalize(`${s.name} ${s.province} ${s.address}`).includes(normalize(query)));
  return (
    <Popover.Root
      open={open}
      onOpenChange={(nextOpen) => {
        setOpen(nextOpen);
        if (nextOpen) setQuery("");
      }}
    >
      <Popover.Anchor asChild>
        <div className="input-box station-picker">
          <span className="station-picker-label">
            {label === "Điểm đi" ? <MapPin size={13} /> : <LocateFixed size={13} />} {label}
          </span>
          <Popover.Trigger
            type="button"
            className="location-display"
            aria-label={`Chọn ${label.toLowerCase()}: ${selected ? `${selected.province} (${selected.name})` : "Chọn bến xe"}`}
          >
            <span>{selected ? `${selected.province} (${selected.name})` : "Chọn bến xe"}</span>
            <ChevronDown size={12} />
          </Popover.Trigger>
          {children}
          <Popover.Content
            className="station-modal"
            aria-label={`Chọn ${label.toLowerCase()}`}
            align="start"
            sideOffset={8}
            collisionPadding={12}
            onOpenAutoFocus={(event) => {
              event.preventDefault();
              searchRef.current?.focus({ preventScroll: true });
            }}
          >
            <div className="modal-search-box">
              <Input
                ref={searchRef}
                aria-label={`Tìm ${label.toLowerCase()}`}
                onKeyDown={(event) => {
                  if (event.key === "Enter") event.preventDefault();
                }}
                placeholder="Tìm tỉnh hoặc bến xe..."
                value={query}
                onChange={(e) => setQuery(e.target.value)}
              />
            </div>
            <div className="modal-content-list">
              {[...new Set(visible.map((s) => s.province))].map((province) => (
                <div className="province-group" key={province}>
                  <div className="province-header">
                    <Building2 size={14} />
                    {province}
                  </div>
                  {visible
                    .filter((s) => s.province === province)
                    .map((s) => (
                      <button
                        key={s.id}
                        type="button"
                        className="station-item"
                        aria-pressed={s.id === value}
                        onClick={() => {
                          onChange(s.id);
                          setOpen(false);
                        }}
                      >
                        <span>{s.name}</span>
                        {s.id === value && <Check size={16} />}
                      </button>
                    ))}
                </div>
              ))}
              {!visible.length && <div className="station-no-results">Không tìm thấy bến xe phù hợp</div>}
            </div>
          </Popover.Content>
        </div>
      </Popover.Anchor>
    </Popover.Root>
  );
}
