import { useMutation, useQueryClient } from "@tanstack/react-query";
import { transportKeys } from "../queries/keys";
export function useTransportAction<T>(action: (value: T) => Promise<unknown>) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: action,
    onSuccess: () => client.invalidateQueries({ queryKey: transportKeys.all }),
  });
}
