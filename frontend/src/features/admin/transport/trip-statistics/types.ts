export interface TripStatistic {
  source: "MANUAL" | "BOOKING";
  bookingObservedAt: string | null;
  revisionToken: string;
  tripId: number;
  tripCode: string;
  routeId: number;
  routeName: string;
  departureAt: string;
  capacitySnapshot: number | null;
  occupancyPercent: number | null;
  validTicketCount: number;
  collectedAmount: number;
  refundedAmount: number;
  updatedAt: string | null;
}
