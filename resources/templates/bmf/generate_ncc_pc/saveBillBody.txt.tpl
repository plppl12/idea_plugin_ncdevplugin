/*[- 单据保存动作的实现片段，保留 SAVEBASE 和 SAVE 的流程调用。
-]*/            if (param.getBillCard() == null) {
                throw new BusinessException("保存需传入单据卡片");
            }
            param.getBillCard().setPageid(param.getPageCode());
            Object converted = new ExtBillCardConvertProcessor().fromExtBillCard(param.getBillCard());
            if (converted instanceof Object[] && ((Object[]) converted).length == 1) {
                converted = ((Object[]) converted)[0];
            }
            if (!BillActionSupport4Client.BILL_CLASS.isInstance(converted)) {
                throw new BusinessException("每次保存需要传入一张与元数据匹配的单据");
            }
            AggregatedValueObject saved = BillActionSupport4Client.save(BillActionSupport4Client.BILL_CLASS.cast(converted));
            return buildResult(param, param.getBillCard().getHead() != null, null, saved);
