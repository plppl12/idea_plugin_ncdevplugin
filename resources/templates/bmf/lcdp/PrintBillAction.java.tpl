import nccloud.web.platform.print.AbstractPrintAction;

public final class PrintBillAction extends AbstractPrintAction {
    @Override
    public String getPrintServiceModule() {
        return "[(${module})]";
    }

    @Override
    public String getPrintServiceName() {
        return "[(${service})]";
    }
}
